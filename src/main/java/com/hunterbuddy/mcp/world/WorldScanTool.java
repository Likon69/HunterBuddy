package com.hunterbuddy.mcp.world;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class WorldScanTool extends McpGameTool {
    public WorldScanTool(McpClientThread client, McpGame game) { super(client, game); }
    public WorldScanTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "world_scan"; }
    public String description() { return "Read allowed block types in loaded chunks within sixty-four blocks."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"blocks\":{\"type\":\"array\",\"items\":{\"type\":\"string\",\"enum\":[\"obsidian\",\"nether_portal\",\"chest\",\"ender_chest\",\"shulker_box\",\"lava\",\"water\",\"spawner\",\"bed\",\"sign\"]}},\"radius\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":64}},\"additionalProperties\":false,\"required\":[\"blocks\"]}"
        ).getAsJsonObject(); }

    protected CompletionStage<JsonObject> execute(JsonObject args) { return game.world.scan(args); }
}
