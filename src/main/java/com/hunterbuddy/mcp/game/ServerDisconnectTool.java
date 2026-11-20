package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.server.McpGame;
import com.hunterbuddy.mcp.server.McpGameTool;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpPermissions;

public final class ServerDisconnectTool extends McpGameTool {
    public ServerDisconnectTool(McpClientThread client, McpGame game) { super(client, game); }
    public ServerDisconnectTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "server_disconnect"; }
    public String description() { return "Request the vanilla pause-menu disconnection flow; confirm=true is required."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString(
        "{\"type\":\"object\",\"properties\":{\"confirm\":{\"type\":\"boolean\"}},\"required\":[\"confirm\"],\"additionalProperties\":false}").getAsJsonObject(); }
    protected boolean needsWorld() { return false; }
    protected CompletionStage<JsonObject> execute(JsonObject args) {
        McpInputs.only(args, "confirm"); McpPermissions.confirm(true, McpInputs.flag(args, "confirm"));
        return ready(game.servers.disconnect());
    }
}
