package com.hunterbuddy.mcp.world;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class WorldBlockTool extends McpGameTool {
    public WorldBlockTool(McpClientThread client, McpGame game) { super(client, game); }
    public WorldBlockTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "world_block"; }
    public String description() { return "Read a block from an already loaded chunk at a relative position."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"x\":{\"type\":\"number\"},\"y\":{\"type\":\"number\"},\"z\":{\"type\":\"number\"}},\"additionalProperties\":false,\"required\":[\"x\",\"y\",\"z\"]}"
        ).getAsJsonObject(); }

    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.world.block(args)); }
}
