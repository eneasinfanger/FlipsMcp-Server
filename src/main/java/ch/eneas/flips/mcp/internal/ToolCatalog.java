package ch.eneas.flips.mcp.internal;

import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * Every tool the server offers. Free of the world, so a test can build the list and compare it with
 * {@code bridge/tools.json}.
 */
final class ToolCatalog {
    private ToolCatalog() {
    }

    static List<McpTool> build(MainThread mainThread, McpConfig config, WorldTools worldTools, Logger logger,
                               EntryValidator validator, boolean fawe) {
        Chunks chunks = new Chunks(mainThread, config.maxChunksPerCall(), config.chunkLoadTimeout());
        UndoHistory history = new UndoHistory(config.undoHistory());
        CommandPolicy policy = config.commandPolicy();
        List<McpTool> tools = new ArrayList<>(new BlockTools(mainThread, config, history).tools());
        tools.addAll(worldTools.tools());
        tools.addAll(new InspectTools(mainThread, chunks).tools());
        tools.addAll(new HistoryTools(history, config.undoHistory()).tools());
        tools.addAll(new RenderTools(chunks).tools());
        tools.addAll(new SearchTools(chunks, config.maxStructureBlocks()).tools());
        tools.addAll(new StructureTools(mainThread, logger).tools());
        tools.addAll(new ContainerTools(mainThread).tools());
        tools.addAll(new DatapackTools(mainThread, policy, config.maxStructureBlocks(), validator).tools());
        if (config.commandsEnabled()) {
            tools.addAll(new CommandTools(mainThread, policy, logger).tools());
        }
        if (fawe) {
            tools.addAll(FaweBundle.tools(mainThread, config, history));
        }
        return tools;
    }
}
