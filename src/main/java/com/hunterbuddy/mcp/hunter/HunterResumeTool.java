package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class HunterResumeTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    public HunterResumeTool(McpClientThread client, McpCoords coords) { this.client = client; this.coords = coords; }
    public String name() { return "hunter_resume"; }
    public String description() { return "Resume HunterBot through the map pause control."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args);
        return client.world(() -> HunterMcpBridge.pause(false, coords).toString());
    }
}
