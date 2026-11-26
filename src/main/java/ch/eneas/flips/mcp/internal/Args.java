package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

record Args(JsonObject json) {
    static Args of(JsonElement element) {
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("Expected an object");
        }
        return new Args(element.getAsJsonObject());
    }

    String string(String name) {
        JsonElement e = json.get(name);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("'" + name + "' must be a string");
        }
        return e.getAsString();
    }

    int integer(String name) {
        JsonElement e = json.get(name);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("'" + name + "' must be an integer");
        }
        double d = e.getAsDouble();
        if (d != Math.rint(d) || Math.abs(d) > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("'" + name + "' must be an integer");
        }
        return (int) d;
    }

    boolean has(String name) {
        JsonElement e = json.get(name);
        return e != null && !e.isJsonNull();
    }

    String string(String name, String fallback) {
        return has(name) ? string(name) : fallback;
    }

    long longValue(String name) {
        JsonElement e = json.get(name);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("'" + name + "' must be an integer");
        }
        double d = e.getAsDouble();
        if (d != Math.rint(d)) {
            throw new IllegalArgumentException("'" + name + "' must be an integer");
        }
        return e.getAsLong();
    }

    JsonObject object(String name) {
        JsonElement e = json.get(name);
        if (e == null || !e.isJsonObject()) {
            throw new IllegalArgumentException("'" + name + "' must be an object");
        }
        return e.getAsJsonObject();
    }

    int integer(String name, int fallback) {
        JsonElement e = json.get(name);
        return e == null || e.isJsonNull() ? fallback : integer(name);
    }

    boolean bool(String name, boolean fallback) {
        JsonElement e = json.get(name);
        if (e == null || e.isJsonNull()) {
            return fallback;
        }
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("'" + name + "' must be a boolean");
        }
        return e.getAsBoolean();
    }

    JsonArray array(String name) {
        JsonElement e = json.get(name);
        if (e == null || !e.isJsonArray()) {
            throw new IllegalArgumentException("'" + name + "' must be an array");
        }
        return e.getAsJsonArray();
    }
}
