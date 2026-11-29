package ch.eneas.flips.mcp.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Finds out whether a world still depends on a dimension. The server stops at its start if the level.dat of a world
 * lists a dimension that no datapack defines any more.
 */
final class DimensionUse {
    private DimensionUse() {
    }

    /**
     * @param worldFolder the folder of the main world
     * @param dimensions  ids like {@code my_pack:sea}
     * @return the dimensions that the level.dat names or that have saved data below {@code dimensions/}
     */
    static List<String> inUse(Path worldFolder, List<String> dimensions) {
        byte[] levelDat = readLevelDat(worldFolder.resolve("level.dat"));
        return dimensions.stream().filter(id -> {
            String[] parts = id.split(":", 2);
            return contains(levelDat, id.getBytes(StandardCharsets.UTF_8))
                || Files.isDirectory(worldFolder.resolve("dimensions").resolve(parts[0]).resolve(parts[1]));
        }).toList();
    }

    private static byte[] readLevelDat(Path file) {
        if (!Files.isRegularFile(file)) {
            return new byte[0];
        }
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean contains(byte[] data, byte[] needle) {
        outer:
        for (int i = 0; i <= data.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (data[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
