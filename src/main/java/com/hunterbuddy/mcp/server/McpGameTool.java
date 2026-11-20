package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.control.McpControl;

public abstract class McpGameTool implements McpTool {
    protected final McpGame game;
    private final McpClientThread client;
    private final McpControl control;
    protected McpGameTool(McpClientThread client, McpGame game) { this(client, game, game.control); }
    protected McpGameTool(McpClientThread client, McpGame game, McpControl control) { this.client = client; this.game = game; this.control = control; }
    protected abstract CompletionStage<JsonObject> execute(JsonObject args);
    protected boolean needsControl(JsonObject args) { return false; }
    protected boolean needsWorld() { return true; }
    public CompletionStage<String> callAsync(JsonObject args) throws Exception {
        java.util.concurrent.Callable<CompletionStage<JsonObject>> action = () -> {
            if (needsControl(args)) { control.require(); if (game != null) game.requireReady(); }
            JsonObject schema = inputSchema();
            if (schema.has("required")) for (var name : schema.getAsJsonArray("required")) if (!args.has(name.getAsString())) throw new IllegalArgumentException
                ("missing " + name.getAsString());
            return execute(args);
        };
        return (needsWorld() ? client.world(action) : client.call(action)).thenApply(JsonObject::toString);
    }
    public String call(JsonObject args) throws Exception { return callAsync(args).toCompletableFuture().get(); }
    protected static CompletionStage<JsonObject> ready(JsonObject value) { return java.util.concurrent.CompletableFuture.completedFuture(value); }
}
