package com.hunterbuddy.mcp.inventory;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class InventoryTool extends McpGameTool {
    public InventoryTool(McpClientThread client, McpGame game) { super(client, game); }
    public InventoryTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "inventory"; }
    public String description() { return "Read player inventory, equipment and held slot; acknowledge an inventory observation."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}").getAsJsonObject(); }
    
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.inventory.inventory(args)); }
}
