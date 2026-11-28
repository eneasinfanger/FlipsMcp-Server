package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

final class HistoryTools implements ToolProvider {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,32}");

    private final UndoHistory history;
    private final int capacity;

    HistoryTools(UndoHistory history, int capacity) {
        this.history = history;
        this.capacity = capacity;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("undo", "Reverts the most recent edits made by any of the editing tools. Only the last "
                + capacity + " edits are kept.",
                schema("""
                    {"type":"object","properties":{
                      "count":{"type":"integer","minimum":1,"description":"How many edits to revert, newest first, default 1"}
                    }}"""), this::undo),
            new McpTool("list_history", "Lists the edits that can be undone, newest first, and the checkpoints.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::list),
            new McpTool("checkpoint", "Marks the current state with a name. undo_to reverts everything made after it.",
                schema("""
                    {"type":"object","properties":{"name":{"type":"string","pattern":"^[a-z0-9_]{1,32}$"}},
                    "required":["name"]}"""), this::checkpoint),
            new McpTool("undo_to", "Reverts every edit made after a checkpoint, newest first.",
                schema("""
                    {"type":"object","properties":{"name":{"type":"string"}},"required":["name"]}"""), this::undoTo)
        );
    }

    private String undo(Args args) {
        int count = args.integer("count", 1);
        if (count < 1) {
            throw new IllegalArgumentException("'count' must be at least 1");
        }
        List<String> messages = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            var item = history.pop();
            if (item.isEmpty()) {
                if (messages.isEmpty()) {
                    throw new IllegalArgumentException("Nothing to undo");
                }
                messages.add("Nothing more to undo");
                break;
            }
            messages.add(item.get().entry().revert());
        }
        return String.join("\n", messages);
    }

    private String list(Args args) {
        StringBuilder out = new StringBuilder();
        List<UndoHistory.Item> items = history.items();
        if (items.isEmpty()) {
            out.append("No edits to undo\n");
        } else {
            out.append("Edits, newest first:\n");
            items.forEach(i -> out.append(i.id()).append(": ").append(i.label()).append('\n'));
        }
        List<String> checkpoints = history.checkpointNames();
        out.append(checkpoints.isEmpty() ? "No checkpoints" : "Checkpoints: " + String.join(", ", checkpoints));
        return out.toString();
    }

    private String checkpoint(Args args) {
        String name = args.string("name");
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'name' must be 1 to 32 characters of a-z, 0-9 and _");
        }
        history.checkpoint(name);
        return "Checkpoint '" + name + "' set";
    }

    private String undoTo(Args args) {
        List<UndoHistory.Item> items = history.popSince(args.string("name"));
        if (items.isEmpty()) {
            return "Nothing was edited since the checkpoint";
        }
        List<String> messages = new ArrayList<>();
        items.forEach(i -> messages.add(i.entry().revert()));
        return String.join("\n", messages);
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
