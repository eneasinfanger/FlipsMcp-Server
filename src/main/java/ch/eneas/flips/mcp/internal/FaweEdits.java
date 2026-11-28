package ch.eneas.flips.mcp.internal;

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

/**
 * What the FastAsyncWorldEdit tools have in common. Only load this class if the plugin is installed.
 */
final class FaweEdits {
    private final MainThread mainThread;
    private final UndoHistory history;
    private final int maxBlocks;

    FaweEdits(MainThread mainThread, McpConfig config, UndoHistory history) {
        this.mainThread = mainThread;
        this.history = history;
        maxBlocks = config.faweMaxBlocks();
    }

    @FunctionalInterface
    interface Edit {
        int run(EditSession session, ParserContext context);
    }

    int maxBlocks() {
        return maxBlocks;
    }

    String edit(World world, String verb, Edit edit) {
        EditSession session = WorldEdit.getInstance().newEditSessionBuilder()
            .world(world)
            .maxBlocks(maxBlocks)
            .changeSet(false, null)
            .build();
        try {
            int changed = edit.run(session, context(world, session));
            return verb + " " + changed + " blocks in " + world.getName() + ". Use undo to revert.";
        } catch (WorldEditException e) {
            throw new IllegalArgumentException(e.getMessage() == null ? "WorldEdit refused the operation" : e.getMessage());
        } finally {
            session.close();
            history.push(() -> revert(world, session));
        }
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
