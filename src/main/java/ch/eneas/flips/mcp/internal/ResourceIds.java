package ch.eneas.flips.mcp.internal;

import java.util.regex.Pattern;

final class ResourceIds {
    private static final Pattern ID = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_.-]+(/[a-z0-9_.-]+)*");

    private ResourceIds() {
    }

    /**
     * @return the id with its namespace, {@code minecraft} if it has none
     * @throws IllegalArgumentException with a message for the client if it is not an id
     */
    static String namespaced(String field, String id) {
        if (id.length() > 150 || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("'" + field + "' must be an id like minecraft:village_plains or "
                + "my_pack:ruin/start, in lower case");
        }
        return id.contains(":") ? id : "minecraft:" + id;
    }
}
