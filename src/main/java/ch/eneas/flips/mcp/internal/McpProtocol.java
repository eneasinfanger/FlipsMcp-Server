package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.slf4j.Logger;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The tools-only part of MCP (JSON-RPC 2.0): single requests, no batching, no sessions and no server-to-client messages.
 */
final class McpProtocol {
    private static final List<String> SUPPORTED_VERSIONS = List.of("2024-11-05", "2025-03-26", "2025-06-18", "2025-11-25");
    private static final int PARSE_ERROR = -32700;
    private static final int INVALID_REQUEST = -32600;
    private static final int METHOD_NOT_FOUND = -32601;
    private static final int INVALID_PARAMS = -32602;

    private final String serverName;
    private final String serverVersion;
    private final Map<String, McpTool> tools = new LinkedHashMap<>();
    private final Logger logger;

    McpProtocol(String serverName, String serverVersion, List<McpTool> tools, Logger logger) {
        this.serverName = serverName;
        this.serverVersion = serverVersion;
        this.logger = logger;
        tools.forEach(t -> this.tools.put(t.name(), t));
    }

    /**
     * @return the JSON response, or empty if the message needs none (a notification or a response)
     */
    Optional<String> handle(String body) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(body);
        } catch (JsonParseException e) {
            return Optional.of(error(null, PARSE_ERROR, "Parse error"));
        }
        if (!parsed.isJsonObject()) {
            return Optional.of(error(null, INVALID_REQUEST, "Expected a single JSON-RPC request object"));
        }
        JsonObject message = parsed.getAsJsonObject();
        JsonElement id = message.get("id");
        JsonElement method = message.get("method");
        if (method == null || !method.isJsonPrimitive() || !method.getAsJsonPrimitive().isString()) {
            return id == null ? Optional.empty() : Optional.of(error(id, INVALID_REQUEST, "Missing method"));
        }
        if (id == null) {
            return Optional.empty();
        }
        JsonObject params = message.get("params") instanceof JsonObject o ? o : new JsonObject();
        try {
            return Optional.of(result(id, dispatch(method.getAsString(), params)));
        } catch (RpcException e) {
            return Optional.of(error(id, e.code, e.getMessage()));
        }
    }

    private JsonObject dispatch(String method, JsonObject params) {
        return switch (method) {
            case "initialize" -> initialize(params);
            case "ping" -> new JsonObject();
            case "tools/list" -> listTools();
            case "tools/call" -> callTool(params);
            default -> throw new RpcException(METHOD_NOT_FOUND, "Method not found: " + method);
        };
    }

    private JsonObject initialize(JsonObject params) {
        JsonElement requested = params.get("protocolVersion");
        String version = requested != null && requested.isJsonPrimitive()
            && SUPPORTED_VERSIONS.contains(requested.getAsString())
            ? requested.getAsString() : SUPPORTED_VERSIONS.getLast();

        JsonObject capabilities = new JsonObject();
        capabilities.add("tools", new JsonObject());
        JsonObject info = new JsonObject();
        info.addProperty("name", serverName);
        info.addProperty("version", serverVersion);
        JsonObject result = new JsonObject();
        result.addProperty("protocolVersion", version);
        result.add("capabilities", capabilities);
        result.add("serverInfo", info);
        return result;
    }

    private JsonObject listTools() {
        JsonArray array = new JsonArray();
        for (McpTool tool : tools.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", tool.name());
            o.addProperty("description", tool.description());
            o.add("inputSchema", tool.inputSchema());
            array.add(o);
        }
        JsonObject result = new JsonObject();
        result.add("tools", array);
        return result;
    }

    private JsonObject callTool(JsonObject params) {
        JsonElement name = params.get("name");
        if (name == null || !name.isJsonPrimitive()) {
            throw new RpcException(INVALID_PARAMS, "Missing tool name");
        }
        McpTool tool = tools.get(name.getAsString());
        if (tool == null) {
            throw new RpcException(INVALID_PARAMS, "Unknown tool: " + name.getAsString());
        }
        JsonObject arguments = params.get("arguments") instanceof JsonObject o ? o : new JsonObject();
        try {
            if (tool.imageHandler() != null) {
                return imageResult(tool.imageHandler().call(new Args(arguments)));
            }
            return toolResult(tool.handler().call(new Args(arguments)), false);
        } catch (IllegalArgumentException e) {
            return toolResult(e.getMessage(), true);
        } catch (Exception e) {
            logger.error("Tool {} failed", tool.name(), e);
            return toolResult("Internal error, see the server log", true);
        }
    }

    private static JsonObject imageResult(McpTool.ImageResult image) {
        JsonObject result = toolResult(image.text(), false);
        JsonObject content = new JsonObject();
        content.addProperty("type", "image");
        content.addProperty("data", java.util.Base64.getEncoder().encodeToString(image.png()));
        content.addProperty("mimeType", "image/png");
        result.getAsJsonArray("content").add(content);
        return result;
    }

    private static JsonObject toolResult(String text, boolean isError) {
        JsonObject content = new JsonObject();
        content.addProperty("type", "text");
        content.addProperty("text", text);
        JsonArray contents = new JsonArray();
        contents.add(content);
        JsonObject result = new JsonObject();
        result.add("content", contents);
        result.addProperty("isError", isError);
        return result;
    }

    private static String result(JsonElement id, JsonObject result) {
        JsonObject response = envelope(id);
        response.add("result", result);
        return response.toString();
    }

    private static String error(JsonElement id, int code, String message) {
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);
        JsonObject response = envelope(id);
        response.add("error", error);
        return response.toString();
    }

    private static JsonObject envelope(JsonElement id) {
        JsonObject response = new JsonObject();
        response.addProperty("jsonrpc", "2.0");
        response.add("id", id == null ? JsonNull.INSTANCE : id);
        return response;
    }

    private static final class RpcException extends RuntimeException {
        private final int code;

        RpcException(int code, String message) {
            super(message);
            this.code = code;
        }
    }
}
