package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;

public final class WaitCancelTool implements McpTool {
    private final McpWaits waits;
    public WaitCancelTool(McpWaits waits) { this.waits = waits; }
    public String name() { return "wait_cancel"; }
    public String description() { return "Cancel an outstanding wait."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"id\":{\"type\":\"string\"}}"); }
    public String call(JsonObject args) {
        McpInputs.only(args, "id");
        return waits.cancel(McpInputs.text(args, "id", null)).toString();
    }
}
