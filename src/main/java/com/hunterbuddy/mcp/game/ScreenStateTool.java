package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class ScreenStateTool extends McpGameTool {
    public ScreenStateTool(McpClientThread client, McpGame game) { super(client, game); }
    public ScreenStateTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "screen_state"; }
    public String description() { return "Read current screen and slot contents; acknowledge an inventory observation."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}").getAsJsonObject(); }
    
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.inventory.screen(args)); }
}
