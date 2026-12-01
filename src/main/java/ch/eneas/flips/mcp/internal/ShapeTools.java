package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.World;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Shapes that WorldEdit has no command for. Only load this class if FastAsyncWorldEdit is installed.
 */
final class ShapeTools implements ToolProvider {
    private static final int MAX_RADIUS = 256;
    private static final int MAX_THICKNESS = 8;
    private static final int MAX_DISTANCE = 1000;
    private static final String PATTERN_DESCRIPTION =
        "A WorldEdit pattern like 'stone', '50%stone,50%cobblestone' or 'oak_stairs[facing=north]'";

    private final FaweEdits edits;

    ShapeTools(FaweEdits edits) {
        this.edits = edits;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("build_shape", "Builds an ellipsoid, a dome, a bowl, a cone or frustum, a torus, a line or a curve. "
                + "(x, y, z) is the center of an ellipsoid or a torus, the center of the base of a dome, a cone and a "
                + "frustum, the center of the rim of a bowl, and the start of a line or a curve. A dome is the upper half of an "
                + "ellipsoid, a bowl the lower half (a hull, a basin), and a hollow dome or bowl has no flat side. A hollow "
                + "cone, frustum or cylinder has no top and no bottom (a cylinder is only its walls), and a hollow "
                + "tapered one is a stack of rings that touch only at their edges, so light shines through where the "
                + "radius steps unless 'watertight' is set. A cone is a "
                + "frustum with top_radius 0, a cylinder one with the same radius at both ends, and with radius_z and "
                + "top_radius_z the layers are ellipses (an elliptic cylinder). A curve bends towards "
                + "its control point. Can be undone with undo.",
                FaweEdits.withOptions(schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "shape":{"type":"string","enum":["ellipsoid","dome","bowl","frustum","torus","line","curve"]},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"},
                      "radius_x":{"type":"integer","description":"Ellipsoid, dome and bowl"},
                      "radius_y":{"type":"integer","description":"Ellipsoid, dome and bowl, the height or depth of a dome or bowl"},
                      "radius_z":{"type":"integer","description":"Ellipsoid, dome and bowl, and the radius along z of the bottom of a frustum"},
                      "radius":{"type":"integer","description":"Radius of the bottom of a frustum (along x)"},
                      "top_radius":{"type":"integer","description":"Radius of the top of a frustum, default 0 for a cone"},
                      "top_radius_z":{"type":"integer","description":"Frustum, radius along z of the top, default top_radius"},
                      "height":{"type":"integer","description":"Frustum"},
                      "major_radius":{"type":"integer","description":"Torus, from the center to the middle of the tube"},
                      "minor_radius":{"type":"integer","description":"Torus, the radius of the tube"},
                      "axis":{"type":"string","enum":["x","y","z"],"description":"Torus, the axis it is wound around, default y"},
                      "x2":{"type":"integer","description":"Line and curve, the end"},
                      "y2":{"type":"integer"},"z2":{"type":"integer"},
                      "control_x":{"type":"integer","description":"Curve, the control point"},
                      "control_y":{"type":"integer"},"control_z":{"type":"integer"},
                      "thickness":{"type":"integer","minimum":0,"maximum":8,"description":"Line and curve, radius of the beam, default 0 for single blocks"},
                      "hollow":{"type":"boolean"},
                      "watertight":{"type":"boolean","description":"Hollow frustum, also fill the ledges where the radius steps from one layer to the next, so light and water cannot pass between layers. The top and bottom stay open. Default false"},
                      "pattern":{"type":"string","description":"%s"}
                    },"required":["world","shape","x","y","z","pattern"]}""".formatted(PATTERN_DESCRIPTION))),
                this::buildShape)
        );
    }

    private String buildShape(Args args) {
        World world = edits.world(args.string("world"));
        String shape = args.string("shape");
        int x = args.integer("x");
        int y = args.integer("y");
        int z = args.integer("z");
        boolean hollow = args.bool("hollow", false);
        String pattern = args.string("pattern");
        long limit = 4L * edits.maxBlocks();
        Set<Pos> positions = switch (shape) {
            case "ellipsoid", "dome", "bowl" -> {
                int rx = radius(args, "radius_x");
                int ry = radius(args, "radius_y");
                int rz = radius(args, "radius_z");
                checkBounds((2L * rx + 3) * (2L * ry + 3) * (2L * rz + 3), limit);
                yield Shapes.ellipsoid(x, y, z, rx, ry, rz, hollow, shape.equals("dome") ? 1 : shape.equals("bowl") ? -1 : 0);
            }
            case "frustum" -> {
                int bottom = radius(args, "radius");
                int bottomZ = args.has("radius_z") ? radius(args, "radius_z") : bottom;
                int top = args.integer("top_radius", 0);
                int topZ = args.integer("top_radius_z", top);
                int height = args.integer("height");
                if (top < 0 || top > MAX_RADIUS || topZ < 0 || topZ > MAX_RADIUS || height < 1
                    || height > 4 * MAX_RADIUS) {
                    throw new IllegalArgumentException("'top_radius' and 'top_radius_z' must be 0 to " + MAX_RADIUS
                        + " and 'height' 1 to " + 4 * MAX_RADIUS);
                }
                long widthX = 2L * Math.max(bottom, top) + 3;
                long widthZ = 2L * Math.max(bottomZ, topZ) + 3;
                checkBounds(widthX * widthZ * height, limit);
                yield Shapes.frustum(x, y, z, bottom, bottomZ, top, topZ, height, hollow, args.bool("watertight", false));
            }
            case "torus" -> {
                int major = radius(args, "major_radius");
                int minor = radius(args, "minor_radius");
                String axis = args.string("axis", "y");
                if (!List.of("x", "y", "z").contains(axis)) {
                    throw new IllegalArgumentException("'axis' must be x, y or z");
                }
                long width = 2L * (major + minor) + 3;
                checkBounds(width * width * width, limit);
                yield Shapes.torus(x, y, z, major, minor, axis.charAt(0), hollow);
            }
            case "line" -> {
                Pos end = new Pos(args.integer("x2"), args.integer("y2"), args.integer("z2"));
                int thickness = thickness(args);
                checkDistance(new Pos(x, y, z), end);
                yield Shapes.line(new Pos(x, y, z), end, thickness);
            }
            case "curve" -> {
                Pos end = new Pos(args.integer("x2"), args.integer("y2"), args.integer("z2"));
                Pos control = new Pos(args.integer("control_x"), args.integer("control_y"), args.integer("control_z"));
                int thickness = thickness(args);
                checkDistance(new Pos(x, y, z), end);
                checkDistance(new Pos(x, y, z), control);
                yield Shapes.curve(new Pos(x, y, z), control, end, thickness);
            }
            default -> throw new IllegalArgumentException("Unknown shape '" + shape + "'");
        };
        edits.checkVolume(positions.size());
        Set<BlockVector3> blocks = positions.stream().map(p -> BlockVector3.at(p.x(), p.y(), p.z()))
            .collect(Collectors.toSet());
        Box bounds = Box.of(
            positions.stream().mapToInt(Pos::x).min().orElse(x), positions.stream().mapToInt(Pos::y).min().orElse(y),
            positions.stream().mapToInt(Pos::z).min().orElse(z), positions.stream().mapToInt(Pos::x).max().orElse(x),
            positions.stream().mapToInt(Pos::y).max().orElse(y), positions.stream().mapToInt(Pos::z).max().orElse(z));
        return edits.edit(world, "Built", edits.options(args, bounds), (session, context) ->
            session.setBlocks(blocks, FaweEdits.pattern(pattern, context)));
    }

    private static int radius(Args args, String name) {
        int value = args.integer(name);
        if (value < 1 || value > MAX_RADIUS) {
            throw new IllegalArgumentException("'" + name + "' must be between 1 and " + MAX_RADIUS);
        }
        return value;
    }

    private static int thickness(Args args) {
        int value = args.integer("thickness", 0);
        if (value < 0 || value > MAX_THICKNESS) {
            throw new IllegalArgumentException("'thickness' must be between 0 and " + MAX_THICKNESS);
        }
        return value;
    }

    private static void checkBounds(long volume, long limit) {
        if (volume > limit) {
            throw new IllegalArgumentException("The shape is too large, its bounding box has " + volume + " blocks");
        }
    }

    private static void checkDistance(Pos a, Pos b) {
        if (Math.abs(a.x() - b.x()) > MAX_DISTANCE || Math.abs(a.y() - b.y()) > MAX_DISTANCE
            || Math.abs(a.z() - b.z()) > MAX_DISTANCE) {
            throw new IllegalArgumentException("The points are more than " + MAX_DISTANCE + " blocks apart");
        }
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
