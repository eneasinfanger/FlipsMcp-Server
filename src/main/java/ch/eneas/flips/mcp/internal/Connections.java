package ch.eneas.flips.mcp.internal;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Gate;
import org.bukkit.block.data.type.GlassPane;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Wall;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Sets the connections and shapes of blocks that the game normally works out when a player places them: glass panes
 * and iron bars, fences, walls and stairs. Blocks placed from code keep the state they are given.
 */
final class Connections {
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private Connections() {
    }

    /**
     * Updates every block of the box.
     *
     * @return how many blocks changed
     */
    static int connect(World world, Box box) {
        int changed = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    if (update(world.getBlockAt(x, y, z))) {
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    record Recorded(int x, int y, int z, String previousBlockData) {
    }

    /**
     * Updates every block of the box and remembers what each changed block was before.
     */
    static List<Recorded> connectRecorded(World world, Box box) {
        List<Recorded> changes = new java.util.ArrayList<>();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    String before = block.getBlockData().getAsString();
                    if (update(block)) {
                        changes.add(new Recorded(x, y, z, before));
                    }
                }
            }
        }
        return changes;
    }

    static void restore(World world, List<Recorded> changes) {
        for (Recorded c : changes) {
            world.getBlockAt(c.x(), c.y(), c.z()).setBlockData(org.bukkit.Bukkit.createBlockData(c.previousBlockData()), false);
        }
    }

    /**
     * Updates the blocks at and next to the positions.
     *
     * @return how many blocks changed
     */
    static int connectAround(World world, Collection<Pos> positions) {
        Set<Pos> around = new LinkedHashSet<>();
        for (Pos p : positions) {
            around.add(p);
            around.add(p.offset(1, 0, 0));
            around.add(p.offset(-1, 0, 0));
            around.add(p.offset(0, 1, 0));
            around.add(p.offset(0, -1, 0));
            around.add(p.offset(0, 0, 1));
            around.add(p.offset(0, 0, -1));
        }
        int changed = 0;
        for (Pos p : around) {
            if (p.y() >= world.getMinHeight() && p.y() < world.getMaxHeight() && update(world.getBlockAt(p.x(), p.y(), p.z()))) {
                changed++;
            }
        }
        return changed;
    }

    private static boolean update(Block block) {
        BlockData data = block.getBlockData();
        BlockData updated = data.clone();
        if (updated instanceof Wall wall) {
            wall(block, wall);
        } else if (updated instanceof Stairs stairs) {
            stairs(block, stairs);
        } else if (updated instanceof GlassPane pane) {
            multipleFacing(block, pane, false);
        } else if (updated instanceof org.bukkit.block.data.type.Fence fence) {
            multipleFacing(block, fence, true);
        } else {
            return false;
        }
        if (updated.equals(data)) {
            return false;
        }
        block.setBlockData(updated, false);
        return true;
    }

    private static void multipleFacing(Block block, MultipleFacing data, boolean fence) {
        for (BlockFace face : SIDES) {
            Block next = block.getRelative(face);
            data.setFace(face, fence ? connectsFence(block, next, face) : connectsPane(next, face));
        }
    }

    private static boolean connectsPane(Block next, BlockFace face) {
        BlockData other = next.getBlockData();
        return other instanceof GlassPane || other instanceof Wall || connectsToSolid(other, face);
    }

    private static boolean connectsFence(Block block, Block next, BlockFace face) {
        BlockData other = next.getBlockData();
        if (other instanceof org.bukkit.block.data.type.Fence) {
            return Tag.WOODEN_FENCES.isTagged(block.getType()) == Tag.WOODEN_FENCES.isTagged(next.getType());
        }
        return connectsToGate(other, face) || connectsToSolid(other, face);
    }

    private static void wall(Block block, Wall wall) {
        boolean[] connected = new boolean[4];
        for (int i = 0; i < SIDES.size(); i++) {
            BlockFace face = SIDES.get(i);
            BlockData other = block.getRelative(face).getBlockData();
            connected[i] = other instanceof Wall || other instanceof GlassPane || connectsToGate(other, face)
                || connectsToSolid(other, face);
            boolean tall = connected[i] && block.getRelative(BlockFace.UP).getBlockData() instanceof Wall;
            wall.setHeight(face, !connected[i] ? Wall.Height.NONE : tall ? Wall.Height.TALL : Wall.Height.LOW);
        }
        boolean straight = (connected[0] && connected[2] && !connected[1] && !connected[3])
            || (connected[1] && connected[3] && !connected[0] && !connected[2]);
        Material above = block.getRelative(BlockFace.UP).getType();
        wall.setUp(!straight || !above.isAir());
    }

    private static void stairs(Block block, Stairs stairs) {
        Compass facing = Compass.fromId(stairs.getFacing().name());
        StairShapes.Shape shape = StairShapes.shape(facing, direction -> {
            BlockData other = block.getRelative(BlockFace.valueOf(direction.name())).getBlockData();
            return other instanceof Stairs next && next.getHalf() == stairs.getHalf()
                ? Compass.fromId(next.getFacing().name()) : null;
        });
        stairs.setShape(Stairs.Shape.valueOf(shape.name()));
    }

    private static boolean connectsToGate(BlockData other, BlockFace face) {
        if (!(other instanceof Gate gate)) {
            return false;
        }
        boolean gateAlongX = gate.getFacing() == BlockFace.EAST || gate.getFacing() == BlockFace.WEST;
        boolean faceAlongX = face == BlockFace.EAST || face == BlockFace.WEST;
        return gateAlongX != faceAlongX;
    }

    private static boolean connectsToSolid(BlockData other, BlockFace face) {
        Material type = other.getMaterial();
        if (Tag.LEAVES.isTagged(type) || Tag.SHULKER_BOXES.isTagged(type) || type == Material.BARRIER
            || type == Material.PUMPKIN || type == Material.CARVED_PUMPKIN || type == Material.JACK_O_LANTERN
            || type == Material.MELON) {
            return false;
        }
        return other.isFaceSturdy(face.getOppositeFace(), BlockSupport.FULL);
    }
}
