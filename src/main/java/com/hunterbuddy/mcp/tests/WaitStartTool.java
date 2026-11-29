package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonObject;

import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class WaitStartTool implements McpTool {
    private final McpClientThread client;
    private final McpWaits waits;
    public WaitStartTool(McpClientThread client, McpWaits waits) { this.client = client; this.waits = waits; }
    public String name() { return "wait_start"; }
    public String description() { return "Register one condition after the required log cursor. Conditions (checked at game ticks): log_contains (text), log_contains_any (one to eight texts, the result names the one that matched), action_is, reason_contains, goal_within_chunks, order_state. A scenario that waits for a development trace (goal, cluster, window, signal or timing line) must turn on the hunter-diagnostics setting first."; }
    public JsonObject inputSchema() { return McpInputs.schema(
        "{\"condition\":{\"type\":\"object\",\"minProperties\":1,\"maxProperties\":1},\"from\":{\"type\":\"integer\",\"minimum\":0},\"expires_s\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":600,\"default\":60}}"
        ); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "condition", "from", "expires_s");
        if (!args.has("condition") || !args.get("condition").isJsonObject() || !args.has("from")) throw new IllegalArgumentException("condition and from required");
        long from = McpInputs.integer(args, "from", 0, Long.MAX_VALUE);
        int seconds = (int) McpInputs.integer(args, "expires_s", 60, 600);
        return client.world(() -> {
            JsonObject result = new JsonObject();
            result.addProperty("id", waits.start(args.getAsJsonObject("condition"), from, seconds));
            return result.toString();
        });
    }
}
