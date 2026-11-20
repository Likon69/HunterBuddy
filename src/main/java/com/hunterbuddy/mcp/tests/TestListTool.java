package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonObject;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class TestListTool implements McpTool {
    private final McpTests tests;
    public TestListTool(McpTests tests) { this.tests = tests; }
    public String name() { return "test_list"; }
    public String description() { return "Read summaries of the twenty most recent test records."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception { McpInputs.only(args); return tests.list().toString(); }
}
