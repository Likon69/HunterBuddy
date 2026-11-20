package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public final class McpObservedTool implements McpTool {
    private final McpTool tool;
    private final McpGame game;
    private final McpClientThread client;
    public McpObservedTool(McpTool tool, McpGame game, McpClientThread client) { this.tool = tool; this.game = game; this.client = client; }
    public String name() { return tool.name(); }
    public String description() { return tool.description(); }
    public JsonObject inputSchema() { return tool.inputSchema(); }
    public JsonObject annotations() { return tool.annotations(); }
    public String call(JsonObject args) throws Exception { return callAsync(args).toCompletableFuture().get(); }
    public CompletionStage<String> callAsync(JsonObject args) {
        game.control.touch();
        CompletionStage<String> result;
        try { result = tool.callAsync(args); }
        catch (Exception error) { result = CompletableFuture.failedFuture(error); }
        return result.handle((text, failure) -> {
            if (failure == null && McpAnnotations.effects(name()).equals("none")) return text;
            try { client.call(() -> { if (failure != null) game.failed(); game.audit(name(), args, text, failure); return null; }); }
            catch (Exception error) { if (failure == null) throw new java.util.concurrent.CompletionException(error); }
            if (failure != null) throw new java.util.concurrent.CompletionException(failure);
            return text;
        });
    }
}
