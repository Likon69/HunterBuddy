package com.hunterbuddy.mcp.tests;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class TestBeginTool implements McpTool {
    private final McpClientThread client;
    private final McpTests tests;
    private final java.util.function.Function<java.util.List<String>, JsonObject> settings;
    public TestBeginTool(McpClientThread client, McpTests tests, java.util.function.Function<java.util.List<String>, JsonObject> settings) { this.client = client; this.tests = tests; this.settings = settings; }
    public String name() { return "test_begin"; }
    public String description() { return "Start one test with a scenario, build identity (version, commit, jar file name and md5), log cursor and the values of the listed hunter-* settings."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"scenario\":{\"type\":\"string\",\"maxLength\":256},\"settings\":{\"type\":\"array\",\"maxItems\":32,\"items\":{\"type\":\"string\",\"maxLength\":64}}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "scenario", "settings");
        String scenario = McpInputs.text(args, "scenario", null);
        java.util.List<String> names = new java.util.ArrayList<>();
        if (args.has("settings")) {
            if (!args.get("settings").isJsonArray() || args.getAsJsonArray("settings").size() > 32) throw new IllegalArgumentException("settings must be an array of at most 32 names");
            for (var name : args.getAsJsonArray("settings")) {
                if (!name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString() || name.getAsString().length() > 64) throw new IllegalArgumentException("invalid setting name");
                names.add(name.getAsString());
            }
        }
        return client.world(() -> tests.begin(scenario, settings.apply(names), HunterMcpBridge::testMark).toString());
    }
}
