package com.hunterbuddy.mcp.inventory;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class ContainerOpenTool extends McpGameTool {
    public ContainerOpenTool(McpClientThread client, McpGame game) { super(client, game); }
    public ContainerOpenTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "container_open"; }
    public String description() { return "Open a loaded reachable chest through InventoryBridge and wait up to five seconds."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"},\"z\":{\"type\":\"number\"}},\"additionalProperties\":false,\"required\":[\"x\",\"y\",\"z\"]}"
        ).getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return game.inventory.open(args); }
}
