package ch.eneas.flips.mcp.internal;

import java.util.ArrayList;
import java.util.List;

/**
 * The only class that {@link McpService} uses to reach the FastAsyncWorldEdit tools, so none of their classes is
 * loaded unless the plugin is installed.
 */
final class FaweBundle {
    private FaweBundle() {
    }

    static List<McpTool> tools(MainThread mainThread, McpConfig config, UndoHistory history) {
        FaweEdits edits = new FaweEdits(mainThread, config, history);
        List<McpTool> tools = new ArrayList<>();
        tools.addAll(new FaweTools(edits).tools());
        tools.addAll(new TerrainTools(edits).tools());
        tools.addAll(new ClipboardTools(edits).tools());
        tools.addAll(new ShapeTools(edits).tools());
        return tools;
    }
}
