package ch.eneas.flips.mcp.internal;

import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.util.List;
import java.util.Set;

record McpConfig(
    String token,
    Set<String> allowedOrigins,
    int maxBlocksPerCall,
    int maxStructureBlocks,
    int faweMaxBlocks,
    int undoHistory,
    Duration mainThreadTimeout,
    int maxChunksPerCall,
    Duration chunkLoadTimeout,
    boolean commandsEnabled,
    List<String> commandWhitelist,
    List<String> commandBlacklist,
    List<String> commandBlockedContent
) {
    static McpConfig from(ConfigurationSection c) {
        return new McpConfig(
            c.getString("token", "").strip(),
            Set.copyOf(c.getStringList("allowed-origins")),
            Math.max(1, c.getInt("max-blocks-per-call", 20000)),
            Math.max(1, c.getInt("max-structure-blocks", 250_000)),
            Math.max(1, c.getInt("fawe-max-blocks", 2_000_000)),
            Math.max(1, c.getInt("undo-history", 20)),
            Duration.ofSeconds(Math.max(1, c.getInt("main-thread-timeout-seconds", 20))),
            Math.max(1, c.getInt("max-chunks-per-call", 1024)),
            Duration.ofSeconds(Math.max(1, c.getInt("chunk-load-timeout-seconds", 60))),
            c.getBoolean("commands.enabled", true),
            List.copyOf(c.getStringList("commands.whitelist")),
            List.copyOf(c.getStringList("commands.blacklist")),
            List.copyOf(c.getStringList("commands.blocked-content"))
        );
    }

    CommandPolicy commandPolicy() {
        return new CommandPolicy(commandWhitelist, commandBlacklist, commandBlockedContent);
    }
}
