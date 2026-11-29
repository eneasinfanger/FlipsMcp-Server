package ch.eneas.flips.mcp.internal;

import java.util.List;

final class FunctionLines {
    private FunctionLines() {
    }

    /**
     * The commands among the lines of a function, without blank lines and comments.
     *
     * @throws IllegalArgumentException for a line with a line break (it would hide a second command), a trailing
     *                                  backslash (it joins the next line) or a macro (starting with $), because
     *                                  the command of a macro is only known when the function runs
     */
    static List<String> commands(List<String> lines) {
        return lines.stream().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#")).peek(l -> {
            if (l.contains("\n") || l.contains("\r")) {
                throw new IllegalArgumentException("A line must be one command, without a line break: " + l);
            }
            if (l.endsWith("\\")) {
                throw new IllegalArgumentException("A line may not end with a backslash: " + l);
            }
            if (l.startsWith("$")) {
                throw new IllegalArgumentException("The macro line '" + l + "' cannot be checked, "
                    + "because its command is only known when the function runs");
            }
        }).toList();
    }
}
