package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import java.util.ArrayList;
import java.util.List;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class MapSelectTool implements McpTool {
    private final McpClientThread client;
    private final McpIds ids;
    public MapSelectTool(McpClientThread client, McpIds ids) { this.client = client; this.ids = ids; }
    public String name() { return "map_select"; }
    public String description() { return "Replace the map selection with the supplied branch ids, or clear it."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"ids\":{\"type\":\"array\",\"items\":{\"type\":\"string\"},\"maxItems\":1024},\"dimension\":{\"type\":\"string\"}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "ids", "dimension");
        if (!args.has("ids") || !args.get("ids").isJsonArray() || args.getAsJsonArray("ids").size() > 1024) throw new IllegalArgumentException("ids array required");
        List<String> selected = new ArrayList<>();
        for (var id : args.getAsJsonArray("ids")) {
            if (!id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("invalid branch id");
            selected.add(id.getAsString());
        }
        String dimension = McpInputs.text(args, "dimension", "");
        return client.world(() -> HunterMcpBridge.select(ids, dimension, selected).toString());
    }
}
