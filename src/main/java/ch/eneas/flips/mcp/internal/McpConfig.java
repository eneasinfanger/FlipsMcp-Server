package ch.eneas.flips.mcp.internal;

import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.util.Set;

record McpConfig(
    String token,
    Set<String> allowedOrigins,
    int maxBlocksPerCall,
    int faweMaxBlocks,
    int undoHistory,
    Duration mainThreadTimeout
) {
    static McpConfig from(ConfigurationSection c) {
        return new McpConfig(
            c.getString("token", "").strip(),
            Set.copyOf(c.getStringList("allowed-origins")),
            Math.max(1, c.getInt("max-blocks-per-call", 20000)),
            Math.max(1, c.getInt("fawe-max-blocks", 2_000_000)),
            Math.max(1, c.getInt("undo-history", 20)),
            Duration.ofSeconds(Math.max(1, c.getInt("main-thread-timeout-seconds", 20)))
        );
    }
}
