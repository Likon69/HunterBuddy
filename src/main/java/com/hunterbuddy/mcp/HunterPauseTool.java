package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.HunterMcpBridge;

public final class HunterPauseTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    public HunterPauseTool(McpClientThread client, McpCoords coords) { this.client = client; this.coords = coords; }
    public String name() { return "hunter_pause"; }
    public String description() { return "Pause HunterBot through the map pause control."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args);
        return client.world(() -> HunterMcpBridge.pause(true, coords).toString());
    }
}
