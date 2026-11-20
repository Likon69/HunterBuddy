package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class UseTool extends McpGameTool {
    public UseTool(McpClientThread client, McpGame game) { super(client, game); }
    public UseTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "use"; }
    public String description() { return "Use the held item in air or on a relative block; placement and consumption require confirmation and expect."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"},\"z\":{\"type\":\"number\"},\"face\":{\"type\":\"string\",\"enum\":[\"up\",\"down\",\"north\",\"south\",\"east\",\"west\"]},\"confirm\":{\"type\":\"boolean\"},\"expect\":{\"type\":\"string\",\"enum\":[\"place\",\"consume\"]}},\"additionalProperties\":false}"
        ).getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return game.interactions.use(args); }
}
