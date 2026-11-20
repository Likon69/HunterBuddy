package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class BaritoneTool extends McpGameTool {
    public BaritoneTool(McpClientThread client, McpGame game) { super(client, game); }
    public BaritoneTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "baritone"; }
    public String description() { return "Use the Baritone API; status and settings_get do not need control."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"action\":{\"type\":\"string\",\"enum\":[\"goal\",\"goto\",\"elytra\",\"stop\",\"pause\",\"resume\",\"status\",\"settings_get\",\"settings_set\"]},\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"},\"z\":{\"type\":\"number\"},\"allow_break\":{\"type\":\"boolean\"},\"allow_place\":{\"type\":\"boolean\"},\"confirm\":{\"type\":\"boolean\"},\"name\":{\"type\":\"string\"},\"value\":{}},\"additionalProperties\":false}"
        ).getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return !McpBaritone.readOnly(args); }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.baritone.call(args)); }
}
