package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;

public final class TestListTool implements McpTool {
    private final McpTests tests;
    public TestListTool(McpTests tests) { this.tests = tests; }
    public String name() { return "test_list"; }
    public String description() { return "Read summaries of the twenty most recent test records."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception { McpInputs.only(args); return tests.list().toString(); }
}
