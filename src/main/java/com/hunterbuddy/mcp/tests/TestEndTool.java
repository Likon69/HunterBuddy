package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class TestEndTool implements McpTool {
    private final McpClientThread client;
    private final McpTests tests;
    public TestEndTool(McpClientThread client, McpTests tests) { this.client = client; this.tests = tests; }
    public String name() { return "test_end"; }
    public String description() { return "Finish the active test and write its relative event record to the game test directory."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"result\":{\"type\":\"string\",\"enum\":[\"passed\",\"failed\",\"inconclusive\"]},\"reason\":{\"type\":\"string\",\"maxLength\":512}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "result", "reason");
        String result = McpInputs.text(args, "result", null);
        String reason = McpInputs.text(args, "reason", null);
        JsonObject record = client.call(() -> tests.finish(result, reason, HunterMcpBridge::testMark));
        tests.save(record);
        return record.toString();
    }
}
