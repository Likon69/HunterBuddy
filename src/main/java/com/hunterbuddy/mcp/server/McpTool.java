package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;

public interface McpTool {
    String name();
    String description();
    JsonObject inputSchema();
    String call(JsonObject arguments) throws Exception;
    default JsonObject annotations() { return McpAnnotations.of(name()); }
    default java.util.concurrent.CompletionStage<String> callAsync(JsonObject arguments) throws Exception {
        return java.util.concurrent.CompletableFuture.completedFuture(call(arguments));
    }
}
