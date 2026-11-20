package com.hunterbuddy.mcp.inventory;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class SwapOffhandTool extends McpGameTool {
    public SwapOffhandTool(McpClientThread client, McpGame game) { super(client, game); }
    public SwapOffhandTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "swap_offhand"; }
    public String description() { return "Swap the held and offhand items."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}").getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.interactions.swap(args)); }
}
