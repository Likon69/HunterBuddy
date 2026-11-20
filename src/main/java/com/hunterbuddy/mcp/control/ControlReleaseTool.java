package com.hunterbuddy.mcp.control;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class ControlReleaseTool extends McpGameTool {
    public ControlReleaseTool(McpClientThread client, McpGame game) { super(client, game); }
    public ControlReleaseTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "control_release"; }
    public String description() { return "Release manual control and restore only a pause owned by MCP."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}").getAsJsonObject(); }
    protected boolean needsWorld() { return false; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return game.release(args); }
}
