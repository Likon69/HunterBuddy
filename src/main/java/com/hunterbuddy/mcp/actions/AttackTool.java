package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class AttackTool extends McpGameTool {
    public AttackTool(McpClientThread client, McpGame game) { super(client, game); }
    public AttackTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "attack"; }
    public String description() { return "Attack the current target with confirmation; player targets are refused."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"confirm\":{\"type\":\"boolean\"}},\"additionalProperties\":false,\"required\":[\"confirm\"]}").getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.interactions.attack(args)); }
}
