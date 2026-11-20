package com.hunterbuddy.mcp.inventory;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class SlotClickTool extends McpGameTool {
    public SlotClickTool(McpClientThread client, McpGame game) { super(client, game); }
    public SlotClickTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "slot_click"; }
    public String description() { return "Click a screen slot through a leased server-confirmed InventoryBridge transaction."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"slot\":{\"type\":\"integer\",\"minimum\":0},\"button\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":1},\"mode\":{\"type\":\"string\",\"enum\":[\"pickup\",\"quick_move\",\"swap\"]},\"hotbar\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":8},\"confirm\":{\"type\":\"boolean\"}},\"additionalProperties\":false,\"required\":[\"slot\"]}"
        ).getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return game.inventory.click(args); }
}
