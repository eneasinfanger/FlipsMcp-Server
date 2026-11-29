package ch.eneas.flips.mcp.internal;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class DatapackIssues {
    private static final List<String> MISSING_REFERENCE = List.of(
        "Failed to get element", "Unknown registry key", "Unbound values", "Missing registry");
    private static final Pattern KEY = Pattern.compile("ResourceKey[\\[]([a-z0-9_.:/-]+) / ([a-z0-9_.:/-]+)[\\]]");

    private DatapackIssues() {
    }

    /**
     * Whether a message of the codecs says that the entry names another entry the server has not loaded. That is
     * expected while the other entry is in a pack that was written after the start, because worldgen content is only
     * loaded at a restart.
     */
    static boolean isMissingReference(String message) {
        return MISSING_REFERENCE.stream().anyMatch(message::contains);
    }

    /**
     * @return the registry (like {@code worldgen/configured_feature}) and the id of the entry that a message of the
     * codecs says is missing, if it names one
     */
    static Optional<Missing> missing(String message) {
        Matcher m = KEY.matcher(message);
        if (!isMissingReference(message) || !m.find()) {
            return Optional.empty();
        }
        String registry = m.group(1).startsWith("minecraft:") ? m.group(1).substring("minecraft:".length()) : m.group(1);
        return Optional.of(new Missing(registry, m.group(2)));
    }

    record Missing(String registry, String id) {
    }
}
