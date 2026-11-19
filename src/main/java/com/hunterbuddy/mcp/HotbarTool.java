package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;

public final class HotbarTool extends McpGameTool {
    public HotbarTool(McpClientThread client, McpGame game) { super(client, game); }
    public HotbarTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "hotbar"; }
    public String description() { return "Select a hotbar slot."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{\"slot\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":8}},\"additionalProperties\":false,\"required\":[\"slot\"]}").getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.interactions.hotbar(args)); }
}
