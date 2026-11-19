package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletionStage;

public final class ChatReadTool extends McpGameTool {
    public ChatReadTool(McpClientThread client, McpGame game) { super(client, game); }
    public ChatReadTool(McpClientThread client, McpGame game, McpControl control) { super(client, game, control); }
    public String name() { return "chat_read"; }
    public String description() { return "Read up to two hundred received chat messages; sends no chat."; }
    public JsonObject inputSchema() { return com.google.gson.JsonParser.parseString("{\"type\":\"object\",\"properties\":{\"since\":{\"type\":\"integer\",\"minimum\":0}},\"additionalProperties\":false}").getAsJsonObject(); }
    protected boolean needsWorld() { return false; }
    protected CompletionStage<JsonObject> execute(JsonObject args) { return ready(game.chat.read(args)); }
}
