package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class HunterSettingsSetTool extends McpGameTool {
    public HunterSettingsSetTool(McpClientThread client, McpGame game) { super(client, game); }
    public HunterSettingsSetTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "hunter_settings_set"; }
    public String description() { return "Change one permitted HunterBot setting within its declared bounds."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\"},\"value\":{}},\"additionalProperties\":false,\"required\":[\"name\",\"value\"]}").getAsJsonObject(); }
    protected boolean needsWorld() { return false; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.settings.set(args)); }
}
