package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class MoveTool extends McpGameTool {
    public MoveTool(McpClientThread client, McpGame game) { super(client, game); }
    public MoveTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "move"; }
    public String description() { return "Hold movement keys for one to one hundred game ticks, then release."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"keys\":{\"type\":\"array\",\"items\":{\"type\":\"string\",\"enum\":[\"forward\",\"back\",\"left\",\"right\",\"jump\",\"sneak\",\"sprint\"]}},\"ticks\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":100}},\"additionalProperties\":false,\"required\":[\"keys\",\"ticks\"]}"
        ).getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return game.movement.move(args); }
}
