package ch.eneas.flips.mcp.internal;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

final class RoofBlocks {
    private static final String STAIRS = "_stairs";

    private RoofBlocks() {
    }

    /**
     * Finds the full block that goes with a stair block, for example oak_planks for oak_stairs and stone_bricks for
     * stone_brick_stairs.
     *
     * @param exists whether a block with the name (without namespace) exists
     */
    static Optional<String> fullBlock(String stairs, Predicate<String> exists) {
        String name = stairs.startsWith("minecraft:") ? stairs.substring("minecraft:".length()) : stairs;
        if (!name.endsWith(STAIRS)) {
            return Optional.empty();
        }
        String base = name.substring(0, name.length() - STAIRS.length());
        return List.of(base + "_planks", base, base + "s", base + "_block").stream().filter(exists).findFirst();
    }
}
