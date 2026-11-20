package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class LookTool extends McpGameTool {
    public LookTool(McpClientThread client, McpGame game) { super(client, game); }
    public LookTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "look"; }
    public String description() { return "Set view angles or look at a relative block position."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"yaw\":{\"type\":\"number\"},\"pitch\":{\"type\":\"number\",\"minimum\":-90,\"maximum\":90},\"at\":{\"type\":\"object\",\"properties\":{\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"},\"z\":{\"type\":\"number\"}},\"required\":[\"x\",\"y\",\"z\"],\"additionalProperties\":false}},\"additionalProperties\":false}"
        ).getAsJsonObject(); }
    protected boolean needsControl(JsonObject args) { return true; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.movement.look(args)); }
}
