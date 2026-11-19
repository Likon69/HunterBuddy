package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;

public final class ServerConnectTool extends McpGameTool {
    public ServerConnectTool(McpClientThread client, McpGame game) { super(client, game); }
    public ServerConnectTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "server_connect"; }
    public String description() { return "Join an allowed server from the title, multiplayer or disconnected screen; at most one attempt every sixty seconds."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{\"address\":{\"type\":\"string\"}},\"required\":[\"address\"],\"additionalProperties\":false}").getAsJsonObject(); }
    protected boolean needsWorld() { return false; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.servers.connect(args)); }
}
