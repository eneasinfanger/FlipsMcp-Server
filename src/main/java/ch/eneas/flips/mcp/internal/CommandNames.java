package ch.eneas.flips.mcp.internal;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;

import java.util.Collection;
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
        Set<String> names = new HashSet<>(namespaced(label, known.keySet()));
        names.add(label);
        known.forEach((name, other) -> {
            if (isSame(command, other)) {
                names.add(name.toLowerCase(Locale.ROOT));
            }
        });
        return names;
    }

    /**
     * The names of the form {@code <namespace>:<label>} among the known names. The server registers a command under
     * its label and under the namespaced label, and the two objects can differ in ways {@link #isSame} does not
     * see, so the label is also matched by name.
     */
    static Set<String> namespaced(String label, Collection<String> knownNames) {
        String suffix = ":" + label.toLowerCase(Locale.ROOT);
        Set<String> names = new HashSet<>();
        for (String name : knownNames) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.endsWith(suffix) && lower.indexOf(':') == lower.length() - suffix.length()) {
                names.add(lower);
            }
        }
        return names;
    }

    /**
     * Two commands of the same class with the same name, description and permission are one.
     */
    private static boolean isSame(Command a, Command b) {
        return a == b || a.getClass() == b.getClass() && a.getName().equals(b.getName())
            && Objects.equals(a.getDescription(), b.getDescription())
            && Objects.equals(a.getPermission(), b.getPermission());
    }
}
