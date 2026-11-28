package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.World;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Tools backed by FastAsyncWorldEdit. Only load this class if the plugin is installed.
 */
final class FaweTools implements ToolProvider {
    private static final String PATTERN_DESCRIPTION =
        "A WorldEdit pattern like 'stone', '50%stone,50%cobblestone' or 'oak_stairs[facing=north]'";
    private static final String MASK_DESCRIPTION =
        "A WorldEdit mask like 'stone', 'stone,dirt' or '!air'";

    private final FaweEdits edits;
    private final int maxBlocks;

    FaweTools(FaweEdits edits) {
        this.edits = edits;
        maxBlocks = edits.maxBlocks();
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("fill_pattern", "Fills the cuboid between two corners (inclusive) with a WorldEdit pattern. "
                + "At most " + maxBlocks + " blocks per call. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "pattern":{"type":"string","description":"%s"}
                    },"required":["world","x1","y1","z1","x2","y2","z2","pattern"]}""".formatted(PATTERN_DESCRIPTION)),
                this::fillPattern),
            new McpTool("replace_blocks", "Replaces the blocks matching a mask inside a cuboid with a pattern. "
                + "At most " + maxBlocks + " blocks per call. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "mask":{"type":"string","description":"%s"},
                      "pattern":{"type":"string","description":"%s"}
                    },"required":["world","x1","y1","z1","x2","y2","z2","mask","pattern"]}"""
                    .formatted(MASK_DESCRIPTION, PATTERN_DESCRIPTION)), this::replaceBlocks),
            new McpTool("make_shape", "Builds a sphere, a cylinder or a pyramid. For a sphere (x, y, z) is the center, "
                + "for a cylinder the center of the bottom layer and the cylinder grows upwards by height, for a "
                + "pyramid the center of the bottom layer and the radius is its number of layers. "
                + "Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "shape":{"type":"string","enum":["sphere","cylinder","pyramid"]},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"},
                      "radius":{"type":"integer","minimum":1},
                      "height":{"type":"integer","minimum":1,"description":"Only for cylinders"},
                      "hollow":{"type":"boolean"},
                      "pattern":{"type":"string","description":"%s"}
                    },"required":["world","shape","x","y","z","radius","pattern"]}""".formatted(PATTERN_DESCRIPTION)),
                this::makeShape),
            new McpTool("list_schematics", "Lists the schematic files that paste_schematic can use.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::listSchematics),
            new McpTool("paste_schematic", "Pastes a schematic from the FAWE schematics folder, with its origin at "
                + "the given position. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "name":{"type":"string","description":"File name, see list_schematics"},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"},
                      "rotation":{"type":"integer","enum":[0,90,180,270],"description":"Degrees around the Y axis"},
                      "ignore_air":{"type":"boolean","description":"Keep existing blocks where the schematic has air"}
                    },"required":["world","name","x","y","z"]}"""), this::pasteSchematic)
        );
    }

    private String fillPattern(Args args) {
        World world = edits.world(args.string("world"));
        Box box = FaweEdits.box(args);
        String pattern = args.string("pattern");
        edits.checkVolume(box.volume());
        Region region = FaweEdits.region(world, box);
        return edits.edit(world, "Filled", (session, context) ->
            session.setBlocks(region, FaweEdits.pattern(pattern, context)));
    }

    private String replaceBlocks(Args args) {
        World world = edits.world(args.string("world"));
        Box box = FaweEdits.box(args);
        String mask = args.string("mask");
        String pattern = args.string("pattern");
        edits.checkVolume(box.volume());
        Region region = FaweEdits.region(world, box);
        return edits.edit(world, "Replaced", (session, context) ->
            session.replaceBlocks(region, FaweEdits.mask(mask, context), FaweEdits.pattern(pattern, context)));
    }

    private String makeShape(Args args) {
        World world = edits.world(args.string("world"));
        String shape = args.string("shape");
        BlockVector3 center = BlockVector3.at(args.integer("x"), args.integer("y"), args.integer("z"));
        int radius = args.integer("radius");
        if (radius < 1) {
            throw new IllegalArgumentException("'radius' must be at least 1");
        }
        int height = shape.equals("cylinder") ? args.integer("height") : 0;
        if (shape.equals("cylinder") && height < 1) {
            throw new IllegalArgumentException("'height' must be at least 1");
        }
        boolean filled = !args.bool("hollow", false);
        String pattern = args.string("pattern");
        edits.checkVolume(switch (shape) {
            case "sphere" -> Math.round(4.0 / 3.0 * Math.PI * Math.pow(radius, 3));
            case "cylinder" -> Math.round(Math.PI * radius * radius * height);
            case "pyramid" -> Math.round(4.0 / 3.0 * Math.pow(radius, 3));
            default -> throw new IllegalArgumentException("Unknown shape '" + shape + "'");
        });
        return edits.edit(world, "Built", (session, context) -> {
            Pattern p = FaweEdits.pattern(pattern, context);
            return switch (shape) {
                case "sphere" -> session.makeSphere(center, p, radius, filled);
                case "cylinder" -> session.makeCylinder(center, p, radius, height, filled);
                default -> session.makePyramid(center, p, radius, filled);
            };
        });
    }

    private String listSchematics(Args args) {
        Path folder = WorldEdit.getInstance().getSchematicsFolderPath();
        if (!Files.isDirectory(folder)) {
            return "No schematics";
        }
        try (Stream<Path> files = Files.list(folder)) {
            List<String> names = files
                .filter(Files::isRegularFile)
                .filter(f -> ClipboardFormats.findByFile(f.toFile()) != null)
                .map(f -> f.getFileName().toString())
                .sorted()
                .toList();
            return names.isEmpty() ? "No schematics" : String.join("\n", names);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String pasteSchematic(Args args) {
        World world = edits.world(args.string("world"));
        BlockVector3 position = BlockVector3.at(args.integer("x"), args.integer("y"), args.integer("z"));
        int rotation = args.integer("rotation", 0);
        if (rotation % 90 != 0) {
            throw new IllegalArgumentException("'rotation' must be a multiple of 90");
        }
        boolean ignoreAir = args.bool("ignore_air", false);
        Clipboard clipboard = load(args.string("name"));
        long volume = clipboard.getRegion().getVolume();
        edits.checkVolume(volume);
        return edits.edit(world, "Pasted", (session, context) -> {
            ClipboardHolder holder = new ClipboardHolder(clipboard);
            holder.setTransform(new AffineTransform().rotateY(-rotation));
            Operations.complete(holder.createPaste(session).to(position).ignoreAirBlocks(ignoreAir).build());
            return (int) volume;
        });
    }

    private Clipboard load(String name) {
        Path folder = WorldEdit.getInstance().getSchematicsFolderPath().toAbsolutePath().normalize();
        Path file = null;
        for (String candidate : List.of(name, name + ".schem", name + ".schematic")) {
            Path path = folder.resolve(candidate).normalize();
            if (path.getParent() != null && path.getParent().equals(folder) && Files.isRegularFile(path)) {
                file = path;
                break;
            }
        }
        ClipboardFormat format = file == null ? null : ClipboardFormats.findByFile(file.toFile());
        if (format == null) {
            throw new IllegalArgumentException("Unknown schematic '" + name + "', use list_schematics");
        }
        try (InputStream in = Files.newInputStream(file); ClipboardReader reader = format.getReader(in)) {
            return reader.read();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read the schematic '" + name + "'");
        }
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
