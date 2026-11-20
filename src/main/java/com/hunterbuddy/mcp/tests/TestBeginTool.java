package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class TestBeginTool implements McpTool {
    private final McpClientThread client;
    private final McpTests tests;
    public TestBeginTool(McpClientThread client, McpTests tests) { this.client = client; this.tests = tests; }
    public String name() { return "test_begin"; }
    public String description() { return "Start one test with a scenario, build identity and log cursor."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"scenario\":{\"type\":\"string\",\"maxLength\":256}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "scenario");
        String scenario = McpInputs.text(args, "scenario", null);
        return client.world(() -> tests.begin(scenario, HunterMcpBridge::testMark).toString());
    }
}
