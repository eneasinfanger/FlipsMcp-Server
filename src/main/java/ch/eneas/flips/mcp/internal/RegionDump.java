package ch.eneas.flips.mcp.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class RegionDump {
    private static final String CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private RegionDump() {
    }

    @FunctionalInterface
    interface Blocks {
        String at(int x, int y, int z);
    }

    /**
     * One grid per y level, a character per block. Air is '.', everything else is a palette character.
     */
    static String layers(Box box, Blocks blocks) {
        Map<String, Integer> palette = new LinkedHashMap<>();
        StringBuilder body = new StringBuilder();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            body.append("y=").append(y).append('\n');
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    String block = clean(blocks.at(x, y, z));
                    if (block.equals("air")) {
                        body.append('.');
                    } else {
                        int index = index(palette, block);
                        if (index >= CHARS.length()) {
                            throw new IllegalArgumentException("More than " + CHARS.length()
                                + " different block states, use the format 'runs' or a smaller region");
                        }
                        body.append(CHARS.charAt(index));
                    }
                }
                body.append('\n');
            }
        }
        StringBuilder out = new StringBuilder(header(box)).append("\nrows are z ascending, columns are x ascending, '.' is air\n");
        palette.forEach((block, index) -> out.append(CHARS.charAt(index)).append(" = ").append(block).append('\n'));
        return out.append(body).toString();
    }

    /**
     * One line per (y, z) row with runs of "paletteIndex*length" in x ascending order.
     */
    static String runs(Box box, Blocks blocks) {
        Map<String, Integer> palette = new LinkedHashMap<>();
        StringBuilder body = new StringBuilder();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                body.append("y=").append(y).append(" z=").append(z).append(':');
                int current = -1;
                int length = 0;
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    int index = index(palette, clean(blocks.at(x, y, z)));
                    if (index == current) {
                        length++;
                    } else {
                        appendRun(body, current, length);
                        current = index;
                        length = 1;
                    }
                }
                appendRun(body, current, length);
                body.append('\n');
            }
        }
        StringBuilder out = new StringBuilder(header(box)).append("\nx ascending, runs are index*length\n");
        palette.forEach((block, index) -> out.append(index).append(" = ").append(block).append('\n'));
        return out.append(body).toString();
    }

    /**
     * How many blocks of each type, most frequent first.
     */
    static String counts(Box box, Blocks blocks) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    counts.merge(clean(blocks.at(x, y, z)), 1L, Long::sum);
                }
            }
        }
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        StringBuilder out = new StringBuilder(header(box)).append("\ntotal ").append(box.volume()).append('\n');
        sorted.forEach(e -> out.append(e.getKey()).append(": ").append(e.getValue()).append('\n'));
        return out.toString();
    }

    private static String header(Box box) {
        return "Region x=" + box.minX() + ".." + box.maxX() + " y=" + box.minY() + ".." + box.maxY()
            + " z=" + box.minZ() + ".." + box.maxZ();
    }

    private static void appendRun(StringBuilder out, int index, int length) {
        if (length > 0) {
            out.append(' ').append(index).append('*').append(length);
        }
    }

    private static int index(Map<String, Integer> palette, String block) {
        Integer existing = palette.get(block);
        if (existing != null) {
            return existing;
        }
        int index = palette.size();
        palette.put(block, index);
        return index;
    }

    private static String clean(String block) {
        String name = block.startsWith("minecraft:") ? block.substring("minecraft:".length()) : block;
        return name.equals("cave_air") || name.equals("void_air") ? "air" : name;
    }
}
