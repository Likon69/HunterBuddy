package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class WaitResultTool implements McpTool {
    private final McpWaits waits;
    public WaitResultTool(McpWaits waits) { this.waits = waits; }
    public String name() { return "wait_result"; }
    public String description() { return "Read a wait result, yielding pending within eight seconds without occupying an HTTP worker."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"id\":{\"type\":\"string\"}}"); }
    public CompletionStage<String> callAsync(JsonObject args) {
        McpInputs.only(args, "id");
        return waits.result(McpInputs.text(args, "id", null)).thenApply(JsonObject::toString);
    }
    public String call(JsonObject args) { return callAsync(args).toCompletableFuture().join(); }
}
