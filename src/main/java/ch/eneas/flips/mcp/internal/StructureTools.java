package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.StructureSearchResult;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * Tools around structures: jigsaw blocks (Paper cannot set their data, so the block is set by a command that is built
 * from checked parts), finding the nearest structure, and placing one with the chunks around it loaded.
 */
final class StructureTools implements ToolProvider {
    private static final int MAX_LOCATE_RADIUS = 32;
    private static final int MAX_LOAD_RADIUS = 5;

    private final MainThread mainThread;
    private final Logger logger;

    StructureTools(MainThread mainThread, Logger logger) {
        this.mainThread = mainThread;
        this.logger = logger;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("set_jigsaw", "Sets a jigsaw block with its data, which datapack_save_structure then keeps in "
                + "the template, so that a structure can be made of several pieces: 'name' is what this connector is "
                + "called, 'target' the name of the connector it can join, 'pool' the template pool that is used "
                + "to continue from it. Not recorded in the undo history.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"},
                      "orientation":{"type":"string","enum":%s,"description":"The first part is the direction the \
                    connector faces, the second part the direction the top of the block faces, for example east_up \
                    (faces east) or up_north (faces up, its top is to the north)"},
                      "name":{"type":"string","description":"For example my_pack:door"},
                      "target":{"type":"string","description":"Default minecraft:empty"},
                      "pool":{"type":"string","description":"Default minecraft:empty"},
                      "joint":{"type":"string","enum":["aligned","rollable"],"description":"Default aligned. Only a \
                    connector that faces up or down can be rollable"},
                      "final_state":{"type":"string","description":"The block this one becomes when the structure is \
                    built, default minecraft:air"},
                      "selection_priority":{"type":"integer"},
                      "placement_priority":{"type":"integer"}
                    },"required":["world","x","y","z","orientation","name"]}""".formatted(
                        StructureCommands.ORIENTATIONS.stream().map(o -> "\"" + o + "\"")
                            .toList().toString())), this::setJigsaw),
            new McpTool("locate_structure", "Finds the nearest structure of a kind to a position, like /locate, but "
                + "with a limited radius, which is counted in placement steps of the structure and not in blocks, because the server cannot stop a long search. Chunks in range may be "
                + "generated.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "structure":{"type":"string","description":"For example minecraft:village_plains or my_pack:ruin"},
                      "x":{"type":"integer"},"z":{"type":"integer"},
                      "radius":{"type":"integer","minimum":1,"maximum":%d,"description":"How far to search, counted in steps of the spacing of the structure (a village is placed about every 34 chunks, so 1 is up to about 500 blocks and 8 more than 4000), default 8. The work grows with the square of it"}
                    },"required":["world","structure","x","z"]}""".formatted(MAX_LOCATE_RADIUS)), this::locate),
            new McpTool("place_structure", "Places a structure with its lowest corner or its start at a position, "
                + "like /place, after loading (generating) the chunks around it. type 'structure' is a generated "
                + "structure such as minecraft:village_plains, 'template' a saved .nbt template (it is placed exactly "
                + "as it was saved: NO processor list runs, so block_ignore, waterlogging and similar are not "
                + "applied), 'jigsaw' builds from a template pool the way worldgen does: 'id' is the pool, 'target' "
                + "the name of the connector of the start piece, 'max_depth' how many pieces deep it grows. Use "
                + "'jigsaw' to preview a template with its processor lists (they are part of the pool's elements) and "
                + "its projection. Pools and processor lists are worldgen content, so a pool that was written after the server "
                + "started is only known after a restart. "
                + "Not recorded in the undo history.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "type":{"type":"string","enum":["structure","template","jigsaw"]},
                      "id":{"type":"string"},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"},
                      "target":{"type":"string","description":"jigsaw only, default minecraft:empty"},
                      "max_depth":{"type":"integer","minimum":1,"maximum":20,"description":"jigsaw only, default 7"},
                      "load_radius_chunks":{"type":"integer","minimum":0,"maximum":%d,"description":"Default 3"}
                    },"required":["world","type","id","x","y","z"]}""".formatted(MAX_LOAD_RADIUS)), this::place)
        );
    }

    private String setJigsaw(Args args) {
        int x = args.integer("x");
        int y = args.integer("y");
        int z = args.integer("z");
        String name = ResourceIds.namespaced("name", args.string("name"));
        String target = ResourceIds.namespaced("target", args.string("target", "minecraft:empty"));
        String pool = ResourceIds.namespaced("pool", args.string("pool", "minecraft:empty"));
        String joint = args.string("joint", "aligned");
        String orientation = args.string("orientation");
        String finalState = args.string("final_state", "minecraft:air");
        int selection = args.integer("selection_priority", 0);
        int placement = args.integer("placement_priority", 0);
        return mainThread.call(() -> {
            World world = world(args.string("world"));
            checkHeight(world, y);
            String state = Bukkit.createBlockData(finalState).getAsString();
            String command = StructureCommands.jigsaw(world.getKey().toString(), x, y, z, orientation, name, target,
                pool, joint, state, selection, placement);
            world.getChunkAt(x >> 4, z >> 4);
            return run(command);
        });
    }

    private String locate(Args args) {
        NamespacedKey key = NamespacedKey.fromString(ResourceIds.namespaced("structure", args.string("structure")));
        int x = args.integer("x");
        int z = args.integer("z");
        int radius = Math.max(1, Math.min(MAX_LOCATE_RADIUS, args.integer("radius", 8)));
        return mainThread.call(() -> {
            World world = world(args.string("world"));
            Structure structure = RegistryAccess.registryAccess().getRegistry(RegistryKey.STRUCTURE).get(key);
            if (structure == null) {
                throw new IllegalArgumentException("Unknown structure '" + key + "'");
            }
            StructureSearchResult result = world.locateNearestStructure(new Location(world, x, 64, z), structure,
                radius, false);
            if (result == null) {
                return "No " + key + " within a radius of " + radius + " placement steps of " + x + ", " + z;
            }
            Location found = result.getLocation();
            double distance = Math.hypot(found.getX() - x, found.getZ() - z);
            return "Found " + key + " at x=" + found.getBlockX() + ", z=" + found.getBlockZ() + " (about "
                + Math.round(distance) + " blocks away). Its y is not known, use get_heights there.";
        });
    }

    private String place(Args args) {
        String type = args.string("type");
        String id = ResourceIds.namespaced("id", args.string("id"));
        int x = args.integer("x");
        int y = args.integer("y");
        int z = args.integer("z");
        int load = Math.max(0, Math.min(MAX_LOAD_RADIUS, args.integer("load_radius_chunks", 3)));
        String target = ResourceIds.namespaced("target", args.string("target", "minecraft:empty"));
        int depth = Math.max(1, Math.min(20, args.integer("max_depth", 7)));
        if (!List.of("structure", "template", "jigsaw").contains(type)) {
            throw new IllegalArgumentException("'type' must be structure, template or jigsaw");
        }
        return mainThread.call(() -> {
            World world = world(args.string("world"));
            checkHeight(world, y);
            String dimension = world.getKey().toString();
            String command = switch (type) {
                case "structure" -> StructureCommands.placeStructure(dimension, id, x, y, z);
                case "template" -> StructureCommands.placeTemplate(dimension, id, x, y, z);
                default -> StructureCommands.placeJigsaw(dimension, id, target, depth, x, y, z);
            };
            for (int cx = (x >> 4) - load; cx <= (x >> 4) + load; cx++) {
                for (int cz = (z >> 4) - load; cz <= (z >> 4) + load; cz++) {
                    world.getChunkAt(cx, cz);
                }
            }
            return run(command);
        });
    }

    /** Runs a command that this class built from checked parts. Call it on the main thread. */
    private String run(String command) {
        List<String> output = new ArrayList<>();
        CommandSender sender = Bukkit.createCommandSender(
            c -> output.add(PlainTextComponentSerializer.plainText().serialize(c)));
        logger.info("structure tool: /{}", command);
        boolean success;
        try {
            success = Bukkit.dispatchCommand(sender, command);
        } catch (CommandException e) {
            throw new IllegalArgumentException("The command failed: " + e.getMessage());
        }
        String printed = output.isEmpty() ? "(no output)" : String.join("\n", output);
        if (!success) {
            throw new IllegalArgumentException("The server reported no success: " + printed);
        }
        return printed;
    }

    private static void checkHeight(World world, int y) {
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
            throw new IllegalArgumentException("y is outside the world height " + world.getMinHeight() + ".."
                + (world.getMaxHeight() - 1));
        }
    }

    private static World world(String name) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
            throw new IllegalArgumentException("Unknown world '" + name + "', use list_worlds");
        }
        return world;
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
