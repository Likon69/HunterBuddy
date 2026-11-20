package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class HunterToggleTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    public HunterToggleTool(McpClientThread client, McpCoords coords) { this.client = client; this.coords = coords; }
    public String name() { return "hunter_toggle"; }
    public String description() { return "Set the TreeJava module on or off and return its actual state."; }
    public JsonObject inputSchema() {
        JsonObject schema = McpInputs.schema("{\"on\":{\"type\":\"boolean\"}}");
        JsonArray required = new JsonArray(); required.add("on"); schema.add("required", required);
        return schema;
    }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "on");
        if (!args.has("on") || !args.get("on").isJsonPrimitive() || !args.getAsJsonPrimitive("on").isBoolean()) throw new IllegalArgumentException("on must be a boolean");
        return client.world(() -> HunterMcpBridge.toggle(args.get("on").getAsBoolean(), coords).toString());
    }
}
