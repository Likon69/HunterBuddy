package com.hunterbuddy.mcp.control;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class ControlTakeTool extends McpGameTool {
    public ControlTakeTool(McpClientThread client, McpGame game) { super(client, game); }
    public ControlTakeTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "control_take"; }
    public String description() { return "Take manual control and pause HunterBot through USER_PAUSE."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}").getAsJsonObject(); }
    
    protected CompletionStage<JsonObject> execute(JsonObject args) { return game.take(args); }
}
