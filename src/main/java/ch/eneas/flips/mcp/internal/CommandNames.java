package ch.eneas.flips.mcp.internal;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;

import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

final class CommandNames {
    private CommandNames() {
    }

    /**
     * Every name the command with the label is known under (the label, its aliases and the namespaced forms), empty
     * if there is no such command. Call it on the main thread.
     */
    static Set<String> of(String label) {
        var known = Bukkit.getCommandMap().getKnownCommands();
        Command command = known.get(label);
        if (command == null) {
            return Set.of();
        }
        Set<String> names = new HashSet<>();
        names.add(label);
        known.forEach((name, other) -> {
            if (isSame(command, other)) {
                names.add(name.toLowerCase(Locale.ROOT));
            }
        });
        return names;
    }

    /**
     * The server registers a command under its label and under the namespaced label as two objects, so the same
     * object is not enough. Two commands of the same class with the same name, description and permission are one.
     */
    private static boolean isSame(Command a, Command b) {
        return a == b || a.getClass() == b.getClass() && a.getName().equals(b.getName())
            && Objects.equals(a.getDescription(), b.getDescription())
            && Objects.equals(a.getPermission(), b.getPermission());
    }
}
