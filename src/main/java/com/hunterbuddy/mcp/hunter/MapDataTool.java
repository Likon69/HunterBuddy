package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class MapDataTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    private final McpIds ids;
    public MapDataTool(McpClientThread client, McpCoords coords, McpIds ids) { this.client = client; this.coords = coords; this.ids = ids; }
    public String name() { return "map_data"; }
    public String description() { return "Read a bounded map with source provenance and relative chunk coordinates."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"radius\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":256,\"default\":64},\"dimension\":{\"type\":\"string\"}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "radius", "dimension");
        int radius = (int) McpInputs.integer(args, "radius", 64, 1, 256);
        String dimension = McpInputs.text(args, "dimension", "");
        return client.world(() -> HunterMcpBridge.map(coords, ids, dimension, radius).toString());
    }
}
