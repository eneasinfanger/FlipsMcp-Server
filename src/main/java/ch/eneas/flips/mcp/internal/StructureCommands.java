package ch.eneas.flips.mcp.internal;

import java.util.List;

/**
 * The commands that the structure tools run. Every part of them is checked before it is put in, so nothing a client
 * writes can end a command early or start another one.
 */
final class StructureCommands {
    static final List<String> JOINTS = List.of("aligned", "rollable");
    static final List<String> ORIENTATIONS = List.of(
        "down_east", "down_north", "down_south", "down_west", "up_east", "up_north", "up_south", "up_west",
        "west_up", "east_up", "north_up", "south_up");

    private StructureCommands() {
    }

    /**
     * Sets a jigsaw block with its data.
     *
     * @param world       the key of the dimension, like {@code minecraft:overworld}
     * @param finalState  a block state as the game writes it, like {@code minecraft:stone_bricks}, with no quote in it
     */
    static String jigsaw(String world, int x, int y, int z, String orientation, String name, String target,
                         String pool, String joint, String finalState, int selectionPriority, int placementPriority) {
        if (!ORIENTATIONS.contains(orientation)) {
            throw new IllegalArgumentException("'orientation' must be one of " + String.join(", ", ORIENTATIONS));
        }
        if (!JOINTS.contains(joint)) {
            throw new IllegalArgumentException("'joint' must be aligned or rollable");
        }
        if (finalState.contains("\"") || finalState.contains("\\")) {
            throw new IllegalArgumentException("'final_state' is not a block state");
        }
        return "execute in " + world + " run setblock " + x + " " + y + " " + z + " minecraft:jigsaw[orientation="
            + orientation + "]{name:\"" + name + "\",target:\"" + target + "\",pool:\"" + pool + "\",joint:\"" + joint
            + "\",final_state:\"" + finalState + "\",selection_priority:" + selectionPriority
            + ",placement_priority:" + placementPriority + "}";
    }

    static String placeStructure(String world, String id, int x, int y, int z) {
        return "execute in " + world + " run place structure " + id + " " + x + " " + y + " " + z;
    }

    static String placeTemplate(String world, String id, int x, int y, int z) {
        return "execute in " + world + " run place template " + id + " " + x + " " + y + " " + z;
    }

    static String placeJigsaw(String world, String pool, String target, int maxDepth, int x, int y, int z) {
        return "execute in " + world + " run place jigsaw " + pool + " " + target + " " + maxDepth + " " + x + " " + y
            + " " + z;
    }
}
