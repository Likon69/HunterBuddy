package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class ScreenCloseTool extends McpGameTool {
    public ScreenCloseTool(McpClientThread client, McpGame game) { super(client, game); }
    public ScreenCloseTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "screen_close"; }
    public String description() { return "Close the owned screen when no cursor or transaction is pending."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}").getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.inventory.close(args)); }
}
