package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;

/**
 * A tool. It has a handler that gives text, or an image handler that gives a PNG with a text.
 */
record McpTool(String name, String description, JsonObject inputSchema, Handler handler, ImageHandler imageHandler) {
    McpTool(String name, String description, JsonObject inputSchema, Handler handler) {
        this(name, description, inputSchema, handler, null);
    }

    static McpTool image(String name, String description, JsonObject inputSchema, ImageHandler handler) {
        return new McpTool(name, description, inputSchema, null, handler);
    }

    @FunctionalInterface
    interface Handler {
        /**
         * @throws IllegalArgumentException with a message for the client if the call is invalid
         */
        String call(Args args);
    }

    @FunctionalInterface
    interface ImageHandler {
        /**
         * @throws IllegalArgumentException with a message for the client if the call is invalid
         */
        ImageResult call(Args args);
    }

    /** A PNG image and a text that describes it, like a legend. */
    record ImageResult(String text, byte[] png) {
    }
}
