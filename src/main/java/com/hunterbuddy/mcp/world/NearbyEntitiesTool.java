package com.hunterbuddy.mcp.world;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class NearbyEntitiesTool extends McpGameTool {
    public NearbyEntitiesTool(McpClientThread client, McpGame game) { super(client, game); }
    public NearbyEntitiesTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "nearby_entities"; }
    public String description() { return "Read nearby entity types and relative positions within one hundred twenty-eight blocks."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"radius\":{\"type\":\"number\",\"minimum\":0,\"maximum\":128}},\"additionalProperties\":false}").getAsJsonObject(); }

    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.world.entities(args)); }
}
