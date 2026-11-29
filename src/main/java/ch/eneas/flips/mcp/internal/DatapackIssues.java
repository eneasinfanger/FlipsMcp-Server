package ch.eneas.flips.mcp.internal;

import java.util.List;

final class DatapackIssues {
    private static final List<String> MISSING_REFERENCE = List.of(
        "Failed to get element", "Unknown registry key", "Unbound values", "Missing registry");

    private DatapackIssues() {
    }

    /**
     * Whether a message of the codecs says that the entry names another entry the server has not loaded. That is
     * expected while the other entry is in the same pack, because worldgen content is only loaded at a restart.
     */
    static boolean isMissingReference(String message) {
        return MISSING_REFERENCE.stream().anyMatch(message::contains);
    }
}
