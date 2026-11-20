package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;

public final class HunterStatusTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    public HunterStatusTool(McpClientThread client, McpCoords coords) { this.client = client; this.coords = coords; }
    public String name() { return "hunter_status"; }
    public String description() { return "Read HunterBot activity, goals and behavior engine state."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args);
        return client.world(() -> {
            JsonObject result = HunterMcpBridge.status(coords);
            result.addProperty("mcpActive", true);
            return result.toString();
        });
    }
}
