package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.World;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Named clipboards that are kept in memory until the server stops. Only load this class if FastAsyncWorldEdit is
 * installed.
 */
final class ClipboardTools implements ToolProvider {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,32}");
    private static final int MAX_CLIPBOARDS = 16;
    private static final int MAX_REPEAT = 200;

    private final FaweEdits edits;
    private final Map<String, ClipboardHolder> clipboards = new TreeMap<>();

    ClipboardTools(FaweEdits edits) {
        this.edits = edits;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("copy_region", "Copies the blocks of a box into a named clipboard that is kept in memory (at "
                + "most " + MAX_CLIPBOARDS + ", a name that exists is replaced). The origin is the point that "
                + "paste_clipboard puts at the target position, by default the middle of the bottom layer.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "name":{"type":"string","pattern":"^[a-z0-9_]{1,32}$"},
                      "origin_x":{"type":"integer"},"origin_y":{"type":"integer"},"origin_z":{"type":"integer"}
                    },"required":["world","x1","y1","z1","x2","y2","z2","name"]}"""), this::copy),
            new McpTool("paste_clipboard", "Pastes a clipboard with its origin at the position, including the rotations "
                + "and flips that were applied to it. With 'repeat' and 'step_x/y/z' it pastes a row of copies, for example a "
                + "colonnade. Can be undone with undo.",
                FaweEdits.withOptions(schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},"name":{"type":"string"},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"},
                      "ignore_air":{"type":"boolean","description":"Keep existing blocks where the clipboard has air"},
                      "repeat":{"type":"integer","minimum":1,"maximum":%d,"description":"Paste this many copies, each moved by the step from the one before, default 1"},
                      "step_x":{"type":"integer"},"step_y":{"type":"integer"},"step_z":{"type":"integer"}
                    },"required":["world","name","x","y","z"]}""".formatted(MAX_REPEAT))), this::paste),
            new McpTool("rotate_clipboard", "Rotates a clipboard around the Y axis. It adds to earlier rotations.",
                schema("""
                    {"type":"object","properties":{
                      "name":{"type":"string"},
                      "degrees":{"type":"integer","enum":[-270,-180,-90,90,180,270]}
                    },"required":["name","degrees"]}"""), this::rotate),
            new McpTool("flip_clipboard", "Mirrors a clipboard along an axis, for example 'x' swaps left and right, "
                + "stairs and other directional blocks are mirrored too.",
                schema("""
                    {"type":"object","properties":{
                      "name":{"type":"string"},"axis":{"type":"string","enum":["x","y","z"]}
                    },"required":["name","axis"]}"""), this::flip),
            new McpTool("list_clipboards", "Lists the clipboards with their size and origin.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::list),
            new McpTool("delete_clipboard", "Removes a clipboard from memory.",
                schema("{\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\"}},\"required\":[\"name\"]}"),
                this::delete)
        );
    }

    private String copy(Args args) {
        World world = edits.world(args.string("world"));
        String name = validName(args.string("name"));
        Box box = FaweEdits.box(args);
        edits.checkVolume(box.volume());
        synchronized (clipboards) {
            if (!clipboards.containsKey(name) && clipboards.size() >= MAX_CLIPBOARDS) {
                throw new IllegalArgumentException("There are already " + MAX_CLIPBOARDS + " clipboards, delete one first");
            }
        }
        Region region = FaweEdits.region(world, box);
        BlockVector3 origin = BlockVector3.at(
            args.integer("origin_x", (box.minX() + box.maxX()) / 2),
            args.integer("origin_y", box.minY()),
            args.integer("origin_z", (box.minZ() + box.maxZ()) / 2));
        BlockArrayClipboard clipboard = new BlockArrayClipboard(region);
        clipboard.setOrigin(origin);
        try (EditSession session = WorldEdit.getInstance().newEditSession(world)) {
            ForwardExtentCopy copy = new ForwardExtentCopy(session, region, clipboard, region.getMinimumPoint());
            copy.setCopyingEntities(false);
            Operations.complete(copy);
        } catch (WorldEditException e) {
            throw new IllegalArgumentException(e.getMessage() == null ? "WorldEdit refused the copy" : e.getMessage());
        }
        synchronized (clipboards) {
            clipboards.put(name, new ClipboardHolder(clipboard));
        }
        return "Copied " + box.volume() + " blocks into clipboard '" + name + "' with origin " + describe(origin);
    }

    private String paste(Args args) {
        World world = edits.world(args.string("world"));
        ClipboardHolder holder = get(args.string("name"));
        BlockVector3 position = BlockVector3.at(args.integer("x"), args.integer("y"), args.integer("z"));
        boolean ignoreAir = args.bool("ignore_air", false);
        int repeat = args.integer("repeat", 1);
        if (repeat < 1 || repeat > MAX_REPEAT) {
            throw new IllegalArgumentException("'repeat' must be 1 to " + MAX_REPEAT);
        }
        BlockVector3 step = BlockVector3.at(args.integer("step_x", 0), args.integer("step_y", 0),
            args.integer("step_z", 0));
        Clipboard clipboard = holder.getClipboards().getFirst();
        long volume = clipboard.getRegion().getVolume() * repeat;
        edits.checkVolume(volume);
        BlockVector3 size = clipboard.getDimensions();
        int reach = Math.max(size.x(), Math.max(size.y(), size.z()));
        BlockVector3 last = position.add(step.multiply(repeat - 1));
        Box pasteBox = Box.of(Math.min(position.x(), last.x()) - reach, Math.min(position.y(), last.y()) - reach,
            Math.min(position.z(), last.z()) - reach, Math.max(position.x(), last.x()) + reach,
            Math.max(position.y(), last.y()) + reach, Math.max(position.z(), last.z()) + reach);
        return edits.edit(world, "Pasted", edits.options(args, pasteBox), (session, context) -> {
            for (int i = 0; i < repeat; i++) {
                Operations.complete(holder.createPaste(session).to(position.add(step.multiply(i)))
                    .ignoreAirBlocks(ignoreAir).build());
            }
            return (int) volume;
        });
    }

    private String rotate(Args args) {
        ClipboardHolder holder = get(args.string("name"));
        int degrees = args.integer("degrees");
        if (degrees % 90 != 0) {
            throw new IllegalArgumentException("'degrees' must be a multiple of 90");
        }
        holder.setTransform(holder.getTransform().combine(new AffineTransform().rotateY(-degrees)));
        return "Rotated '" + args.string("name") + "' by " + degrees + " degrees";
    }

    private String flip(Args args) {
        ClipboardHolder holder = get(args.string("name"));
        String axis = args.string("axis");
        Vector3 scale = switch (axis) {
            case "x" -> Vector3.at(-1, 1, 1);
            case "y" -> Vector3.at(1, -1, 1);
            case "z" -> Vector3.at(1, 1, -1);
            default -> throw new IllegalArgumentException("'axis' must be x, y or z");
        };
        holder.setTransform(holder.getTransform().combine(new AffineTransform().scale(scale)));
        return "Flipped '" + args.string("name") + "' along " + axis;
    }

    private String list(Args args) {
        synchronized (clipboards) {
            if (clipboards.isEmpty()) {
                return "No clipboards";
            }
            StringBuilder out = new StringBuilder();
            clipboards.forEach((name, holder) -> {
                Clipboard c = holder.getClipboards().getFirst();
                BlockVector3 size = c.getDimensions();
                out.append(name).append(": ").append(size.x()).append("x").append(size.y()).append("x").append(size.z())
                    .append(", origin ").append(describe(c.getOrigin())).append('\n');
            });
            return out.toString();
        }
    }

    private String delete(Args args) {
        String name = args.string("name");
        synchronized (clipboards) {
            if (clipboards.remove(name) == null) {
                throw new IllegalArgumentException("Unknown clipboard '" + name + "', use list_clipboards");
            }
        }
        return "Deleted clipboard '" + name + "'";
    }

    private ClipboardHolder get(String name) {
        synchronized (clipboards) {
            ClipboardHolder holder = clipboards.get(name);
            if (holder == null) {
                throw new IllegalArgumentException("Unknown clipboard '" + name + "', use list_clipboards");
            }
            return holder;
        }
    }

    private static String validName(String name) {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'name' must be 1 to 32 characters of a-z, 0-9 and _");
        }
        return name;
    }

    private static String describe(BlockVector3 v) {
        return v.x() + " " + v.y() + " " + v.z();
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
