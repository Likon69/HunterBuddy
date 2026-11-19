package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;

public interface McpTool {
    String name();
    String description();
    JsonObject inputSchema();
    String call(JsonObject arguments) throws Exception;
    default java.util.concurrent.CompletionStage<String> callAsync(JsonObject arguments) throws Exception {
        return java.util.concurrent.CompletableFuture.completedFuture(call(arguments));
    }
}
