package ch.eneas.flips.mcp.internal;

import org.bukkit.block.BlockState;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

import java.util.HashMap;
import java.util.Map;

/**
 * What a structure template contains.
 */
final class StructureBlocks {
    private StructureBlocks() {
    }

    /** How often each block is used by the first palette. The kinds of air are kept apart. */
    static Map<String, Integer> counts(Structure structure) {
        Map<String, Integer> blocks = new HashMap<>();
        if (!structure.getPalettes().isEmpty()) {
            for (BlockState state : structure.getPalettes().getFirst().getBlocks()) {
                blocks.merge(state.getType().getKey().toString(), 1, Integer::sum);
            }
        }
        return blocks;
    }

    static int solid(Structure structure) {
        return counts(structure).entrySet().stream().filter(e -> !StructureSummary.isAir(e.getKey()))
            .mapToInt(Map.Entry::getValue).sum();
    }

    static String describe(Structure structure) {
        BlockVector size = structure.getSize();
        return StructureSummary.describe(size.getBlockX(), size.getBlockY(), size.getBlockZ(), counts(structure));
    }
}
