package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.world.World;
import org.bukkit.Bukkit;

import java.util.List;
import java.util.function.Supplier;

/**
 * What the FastAsyncWorldEdit tools have in common. Only load this class if the plugin is installed.
 */
final class FaweEdits {
    static final String WHERE_DESCRIPTION = "A WorldEdit mask. Only blocks that currently match it are changed, "
        + "for example 'stone,dirt' or '!air'";

    private final MainThread mainThread;
    private final UndoHistory history;
    private final int maxBlocks;
    private final int maxConnectBlocks;

    FaweEdits(MainThread mainThread, McpConfig config, UndoHistory history) {
        this.mainThread = mainThread;
        this.history = history;
        maxBlocks = config.faweMaxBlocks();
        maxConnectBlocks = config.maxBlocksPerCall();
    }

    @FunctionalInterface
    interface Edit {
        int run(EditSession session, ParserContext context);
    }

    /**
     * @param where      a mask for the blocks that may be changed, or null for all
     * @param connectBox the box in which to connect panes, fences, walls and stairs after the edit, or null
     */
    record Options(String where, Box connectBox) {
        static final Options NONE = new Options(null, null);
    }

    int maxBlocks() {
        return maxBlocks;
    }

    /**
     * Reads the arguments that {@link #withOptions} adds to the schema of a tool.
     *
     * @param editedBox the box the edit may change, which connect works on
     */
    Options options(Args args, Box editedBox) {
        Box connectBox = null;
        if (args.bool("connect", false)) {
            connectBox = Box.of(editedBox.minX() - 1, editedBox.minY() - 1, editedBox.minZ() - 1,
                editedBox.maxX() + 1, editedBox.maxY() + 1, editedBox.maxZ() + 1);
            if (connectBox.volume() > maxConnectBlocks) {
                throw new IllegalArgumentException("The edit is too large to connect blocks in one go ("
                    + connectBox.volume() + " blocks, the maximum is " + maxConnectBlocks
                    + "), use connect_blocks on parts of it");
            }
        }
        return new Options(args.string("where", null), connectBox);
    }

    /**
     * For tools that have only the 'where' option.
     */
    static Options whereOnly(Args args) {
        return new Options(args.string("where", null), null);
    }

    /**
     * Adds the 'where' property to the input schema of a tool.
     */
    static JsonObject withWhere(JsonObject schema) {
        JsonObject where = new JsonObject();
        where.addProperty("type", "string");
        where.addProperty("description", WHERE_DESCRIPTION);
        schema.getAsJsonObject("properties").add("where", where);
        return schema;
    }

    /**
     * Adds the properties that {@link #options} reads to the input schema of a tool.
     */
    static JsonObject withOptions(JsonObject schema) {
        JsonObject properties = schema.getAsJsonObject("properties");
        JsonObject where = new JsonObject();
        where.addProperty("type", "string");
        where.addProperty("description", WHERE_DESCRIPTION);
        properties.add("where", where);
        JsonObject connect = new JsonObject();
        connect.addProperty("type", "boolean");
        connect.addProperty("description", "Set the connections of glass panes, iron bars, fences, walls and the "
            + "shapes of stairs in the edited area afterwards, default false. Only for areas of up to the "
            + "max-blocks-per-call setting");
        properties.add("connect", connect);
        return schema;
    }

    String edit(World world, String verb, Edit edit) {
        return edit(world, verb, Options.NONE, edit);
    }

    String edit(World world, String verb, Options options, Edit edit) {
        return edit(world, verb, options, edit, () -> "");
    }

    /**
     * @param note text for the result that is read after the edit ran, such as a count the edit worked out
     */
    String edit(World world, String verb, Options options, Edit edit, Supplier<String> note) {
        EditSession session = WorldEdit.getInstance().newEditSessionBuilder()
            .world(world)
            .maxBlocks(maxBlocks)
            .changeSet(false, null)
            .build();
        int changed = 0;
        boolean started = false;
        try {
            ParserContext context = context(world, session);
            if (options.where() != null) {
                session.setMask(mask(options.where(), context));
            }
            started = true;
            changed = edit.run(session, context);
        } catch (WorldEditException e) {
            throw new IllegalArgumentException(e.getMessage() == null ? "WorldEdit refused the operation" : e.getMessage());
        } finally {
            session.close();
            if (started) {
                history.push(verb + " " + changed + " blocks in " + world.getName(), () -> revert(world, session));
            }
        }
        return verb + " " + changed + " blocks in " + world.getName() + note.get() + connect(world, options.connectBox())
            + ". Use undo to revert.";
    }

    /**
     * Runs once the edit is placed and its history entry is pushed, so undo reverts the connections first.
     */
    private String connect(World world, Box box) {
        if (box == null) {
            return "";
        }
        return mainThread.call(() -> {
            org.bukkit.World bukkitWorld = BukkitAdapter.adapt(world);
            List<Connections.Recorded> changes = Connections.connectRecorded(bukkitWorld, box);
            if (!changes.isEmpty()) {
                history.push("Connected " + changes.size() + " blocks in " + world.getName(),
                    () -> mainThread.call(() -> {
                        Connections.restore(bukkitWorld, changes);
                        return "Reverted the connections of " + changes.size() + " blocks in " + world.getName();
                    }));
            }
            return ", connected " + changes.size() + " blocks";
        });
    }

    World world(String name) {
        return mainThread.call(() -> {
            org.bukkit.World world = Bukkit.getWorld(name);
            if (world == null) {
                throw new IllegalArgumentException("Unknown world '" + name + "', use list_worlds");
            }
            return BukkitAdapter.adapt(world);
        });
    }

    void checkVolume(long volume) {
        if (volume > maxBlocks) {
            throw new IllegalArgumentException("The edit has about " + volume + " blocks, the maximum is " + maxBlocks);
        }
    }

    static Box box(Args args) {
        return Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
    }

    static Region region(World world, Box box) {
        return new CuboidRegion(world, BlockVector3.at(box.minX(), box.minY(), box.minZ()),
            BlockVector3.at(box.maxX(), box.maxY(), box.maxZ()));
    }

    static Pattern pattern(String input, ParserContext context) {
        return WorldEdit.getInstance().getPatternFactory().parseFromInput(input, context);
    }

    static Mask mask(String input, ParserContext context) {
        return WorldEdit.getInstance().getMaskFactory().parseFromInput(input, context);
    }

    private static ParserContext context(World world, EditSession session) {
        ParserContext context = new ParserContext();
        context.setWorld(world);
        context.setActor(BukkitAdapter.adapt(Bukkit.getConsoleSender()));
        context.setExtent(session);
        context.setRestricted(true);
        return context;
    }

    private static String revert(World world, EditSession original) {
        try (EditSession session = WorldEdit.getInstance().newEditSession(world)) {
            original.undo(session);
        }
        return "Reverted the last FAWE edit in " + world.getName();
    }
}
