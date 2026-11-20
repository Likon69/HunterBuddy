package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

public final class McpHighwaySummary {
    private McpHighwaySummary() {}

    public static JsonObject of(double distanceBlocks, double corridorBlocks) {
        JsonObject result = new JsonObject();
        result.addProperty("withinCorridor", distanceBlocks <= corridorBlocks);
        boolean far = distanceBlocks > 1024;
        result.add("distanceBlocks", far ? JsonNull.INSTANCE : new com.google.gson.JsonPrimitive(distanceBlocks));
        if (far) result.addProperty("far", true);
        return result;
    }
}
