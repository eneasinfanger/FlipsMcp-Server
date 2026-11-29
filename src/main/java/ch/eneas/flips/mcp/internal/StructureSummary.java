package ch.eneas.flips.mcp.internal;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class StructureSummary {
    private static final int LISTED = 15;
    private static final Set<String> AIR = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");

    private StructureSummary() {
    }

    static boolean isAir(String block) {
        return AIR.contains(block);
    }

    /**
     * @param blocks how often each block of the template is used, the kinds of air apart
     */
    static String describe(int sizeX, int sizeY, int sizeZ, Map<String, Integer> blocks) {
        int air = blocks.entrySet().stream().filter(e -> isAir(e.getKey())).mapToInt(Map.Entry::getValue).sum();
        String airKinds = blocks.entrySet().stream().filter(e -> isAir(e.getKey()))
            .sorted(Map.Entry.comparingByKey())
            .map(e -> e.getKey().substring("minecraft:".length()) + " " + e.getValue())
            .collect(Collectors.joining(", "));
        int solid = blocks.values().stream().mapToInt(Integer::intValue).sum() - air;
        String list = blocks.entrySet().stream()
            .filter(e -> !isAir(e.getKey()))
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .limit(LISTED).map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
        String text = "Size " + sizeX + "x" + sizeY + "x" + sizeZ + " (x, y, z), " + solid + " blocks that are not air, "
            + air + " air" + (airKinds.isEmpty() ? "" : " (" + airKinds + ")") + ", " + blocks.size()
            + " different blocks.";
        if (solid == 0) {
            return text + "\nWARNING: the template has no block but air, it was probably saved from the wrong place.";
        }
        return text + "\nMost used: " + list;
    }
}
