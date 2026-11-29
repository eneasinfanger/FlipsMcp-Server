package ch.eneas.flips.mcp.internal;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Checks the paths of the files of a datapack that a client wants to write.
 */
final class DatapackPaths {
    private static final Pattern PATH = Pattern.compile("data/[a-z0-9_.-]+/[a-z0-9_./-]+");
    private static final List<String> EXTENSIONS = List.of(".json", ".mcfunction", ".txt");
    private static final int MAX_LENGTH = 200;

    private DatapackPaths() {
    }

    /**
     * @return the path, if it is a file with an allowed extension below {@code data/<namespace>/}
     * @throws IllegalArgumentException with a message for the client if it is not
     */
    static String check(String path) {
        if (path.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("The path '" + path + "' is longer than " + MAX_LENGTH + " characters");
        }
        if (!PATH.matcher(path).matches() || path.contains("//") || path.contains("..") || path.endsWith("/")) {
            throw new IllegalArgumentException("The path '" + path + "' must look like "
                + "data/<namespace>/<folder>/<name>.json, in lower case, without '..' or empty parts");
        }
        if (EXTENSIONS.stream().noneMatch(path::endsWith)) {
            throw new IllegalArgumentException("The path '" + path + "' must end with " + String.join(", ", EXTENSIONS));
        }
        return path;
    }
}
