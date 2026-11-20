package com.hunterbuddy.mcp.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.Gson;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public final class McpRpc {
    private final Map<String, McpTool> tools = new LinkedHashMap<>();
    private final String version;
    private final UnaryOperator<String> sanitize;
    private final McpFailures failures;
    private Runnable activity = () -> {};
    public void activity(Runnable callback) { activity = callback; }

    public McpRpc(String version, List<McpTool> tools, UnaryOperator<String> sanitize) {
        this(version, tools, sanitize, new McpFailures(sanitize, ignored -> {}));
    }

    public McpRpc(String version, List<McpTool> tools, UnaryOperator<String> sanitize, McpFailures failures) {
        this.version = version;
        this.sanitize = sanitize;
        this.failures = failures;
        for (McpTool tool : tools) this.tools.put(tool.name(), tool);
    }

    public static boolean supported(String version) {
        return "2025-06-18".equals(version) || "2025-03-26".equals(version);
    }

    public String handle(String body) { return handleAsync(body).toCompletableFuture().join(); }

    public boolean control(String body) {
        try {
            JsonObject request = com.google.gson.JsonParser.parseString(body).getAsJsonObject();
            if (!"tools/call".equals(request.get("method").getAsString())) return false;
            JsonObject params = request.getAsJsonObject("params");
            String name = params.get("name").getAsString();
            if (java.util.List.of("hunter_pause", "hunter_toggle", "wait_cancel", "control_release", "server_disconnect").contains(name)) return true;
            return name.equals("map_order") && "cancel".equals(params.getAsJsonObject("arguments").get("kind").getAsString());
        } catch (RuntimeException error) { return false; }
    }

    public CompletionStage<String> handleAsync(String body) {
        activity.run();
        JsonElement parsed;
        try {
            JsonReader reader = new JsonReader(new StringReader(body));
            reader.setLenient(false);
            parsed = new Gson().getAdapter(JsonElement.class).read(reader);
            if (parsed == null || reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException();
        } catch (Exception error) { return CompletableFuture.completedFuture(error(JsonNull.INSTANCE, -32700, "invalid JSON").toString()); }
        if (!parsed.isJsonObject()) return CompletableFuture.completedFuture(error(JsonNull.INSTANCE, -32600, "invalid request").toString());
        JsonObject request = parsed.getAsJsonObject();
        JsonElement id = request.get("id");
        if (id != null && !id.isJsonNull() && (!id.isJsonPrimitive() || id.getAsJsonPrimitive().isBoolean())) {
            return CompletableFuture.completedFuture(error(JsonNull.INSTANCE, -32600, "invalid request id").toString());
        }
        if (!string(request, "jsonrpc", "2.0")) return CompletableFuture.completedFuture(error(id, -32600, "invalid JSON-RPC version").toString());
        if (!request.has("method")) {
            if (id != null && request.has("result") != request.has("error")) return CompletableFuture.completedFuture(null);
            return CompletableFuture.completedFuture(error(id, -32600, "missing method").toString());
        }
        if (!request.get("method").isJsonPrimitive() || !request.getAsJsonPrimitive("method").isString()) {
            return CompletableFuture.completedFuture(error(id, -32600, "invalid method").toString());
        }
        String method = request.get("method").getAsString();
        if (id == null) return CompletableFuture.completedFuture(null);
        try {
            if (request.has("params") && !request.get("params").isJsonObject()) throw new IllegalArgumentException("params must be an object");
            JsonObject params = request.has("params") ? request.getAsJsonObject("params") : new JsonObject();
            if (method.equals("tools/call")) return call(params).thenApply(result -> response(id, result));
            JsonElement result = switch (method) {
                case "initialize" -> initialize(params);
                case "ping" -> new JsonObject();
                case "tools/list" -> list();
                default -> null;
            };
            if (result == null) return CompletableFuture.completedFuture(error(id, -32601, "unknown method").toString());
            return CompletableFuture.completedFuture(response(id, result));
        } catch (IllegalArgumentException error) {
            return CompletableFuture.completedFuture(error(id, -32602, "invalid parameters").toString());
        }
    }

    private JsonObject initialize(JsonObject params) {
        if (!params.has("protocolVersion") || !params.get("protocolVersion").isJsonPrimitive()
            || !params.getAsJsonPrimitive("protocolVersion").isString()) throw new IllegalArgumentException();
        String requested = params.get("protocolVersion").getAsString();
        JsonObject result = new JsonObject();
        result.addProperty("protocolVersion", supported(requested) ? requested : "2025-06-18");
        JsonObject toolCapabilities = new JsonObject();
        toolCapabilities.addProperty("listChanged", false);
        JsonObject capabilities = new JsonObject();
        capabilities.add("tools", toolCapabilities);
        result.add("capabilities", capabilities);
        JsonObject info = new JsonObject();
        info.addProperty("name", "hunterbuddy");
        info.addProperty("version", version);
        result.add("serverInfo", info);
        return result;
    }

    private JsonObject list() {
        JsonArray entries = new JsonArray();
        for (McpTool tool : tools.values()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", tool.name());
            entry.addProperty("description", tool.description() + " Effects: " + McpAnnotations.effects(tool.name()) + ".");
            entry.add("annotations", tool.annotations());
            entry.add("inputSchema", tool.inputSchema());
            entries.add(entry);
        }
        JsonObject result = new JsonObject();
        result.add("tools", entries);
        return result;
    }

    private CompletionStage<JsonObject> call(JsonObject params) {
        if (!params.has("name") || !params.get("name").isJsonPrimitive()
            || !params.getAsJsonPrimitive("name").isString()) throw new IllegalArgumentException();
        McpTool tool = tools.get(params.get("name").getAsString());
        if (tool == null) throw new IllegalArgumentException();
        if (params.has("arguments") && !params.get("arguments").isJsonObject()) throw new IllegalArgumentException();
        JsonObject arguments = params.has("arguments") ? params.getAsJsonObject("arguments") : new JsonObject();
        CompletionStage<String> execution;
        try { execution = tool.callAsync(arguments); }
        catch (Exception error) { execution = CompletableFuture.failedFuture(error); }
        return execution.handle((text, failure) -> {
            if (failure != null) {
                text = failures.report(tool.name(), failure);
            }
            JsonObject content = new JsonObject();
            content.addProperty("type", "text");
            content.addProperty("text", sanitize.apply(text == null ? "tool failed" : text));
            JsonArray contents = new JsonArray();
            contents.add(content);
            JsonObject result = new JsonObject();
            result.add("content", contents);
            result.addProperty("isError", failure != null);
            return result;
        });
    }

    private static String response(JsonElement id, JsonElement value) {
        JsonObject response = envelope(id);
        response.add("result", value);
        return response.toString();
    }

    private static boolean string(JsonObject object, String key, String value) {
        return object.has(key) && object.get(key).isJsonPrimitive() && object.getAsJsonPrimitive(key).isString() && value.equals(object.get(key).getAsString());
    }

    private static JsonObject envelope(JsonElement id) {
        JsonObject result = new JsonObject();
        result.addProperty("jsonrpc", "2.0");
        result.add("id", id == null ? JsonNull.INSTANCE : id);
        return result;
    }

    private static JsonObject error(JsonElement id, int code, String message) {
        JsonObject result = envelope(id);
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);
        result.add("error", error);
        return result;
    }
}
