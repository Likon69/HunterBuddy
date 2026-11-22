package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class HunterResetTool implements McpTool {
    private final McpClientThread client;
    public HunterResetTool(McpClientThread client) { this.client = client; }
    public String name() { return "hunter_reset"; }
    public String description() { return "Run the module Reset route or Reset map button. Refused while HunterBot is on, gliding or off the ground."; }
    public JsonObject inputSchema() {
        JsonObject schema = McpInputs.schema("{\"target\":{\"type\":\"string\",\"enum\":[\"route\",\"map\"]}}");
        JsonArray required = new JsonArray(); required.add("target"); schema.add("required", required);
        return schema;
    }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "target");
        if (!args.has("target") || !args.get("target").isJsonPrimitive() || !args.getAsJsonPrimitive("target").isString()) throw new IllegalArgumentException("target must be route or map");
        String target = args.get("target").getAsString();
        if (!target.equals("route") && !target.equals("map")) throw new IllegalArgumentException("target must be route or map");
        return client.world(() -> HunterMcpBridge.reset(target));
    }
}
