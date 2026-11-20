package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;

public final class HunterSettingsGetTool extends McpGameTool {
    public HunterSettingsGetTool(McpClientThread client, McpGame game) { super(client, game); }
    public HunterSettingsGetTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "hunter_settings_get"; }
    public String description() { return "Read HunterBot settings with defaults, descriptions and numeric bounds."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}").getAsJsonObject(); }
    protected boolean needsWorld() { return false; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.settings.get(args)); }
}
