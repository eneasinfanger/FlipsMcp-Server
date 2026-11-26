package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;

record McpTool(String name, String description, JsonObject inputSchema, Handler handler) {
    @FunctionalInterface
    interface Handler {
        /**
         * @throws IllegalArgumentException with a message for the client if the call is invalid
         */
        String call(Args args);
    }
}
