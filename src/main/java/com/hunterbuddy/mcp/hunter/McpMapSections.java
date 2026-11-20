package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.mcp.server.McpFailures;

public final class McpMapSections {
    private final JsonObject result;

    public McpMapSections(JsonObject result) { this.result = result; }

    public void read(String name, Runnable section) {
        try { section.run(); }
        catch (RuntimeException failure) {
            JsonObject error = new JsonObject();
            error.addProperty("error", McpFailures.describe(failure));
            result.add(name, error);
            result.addProperty("partial", true);
        }
    }
}
