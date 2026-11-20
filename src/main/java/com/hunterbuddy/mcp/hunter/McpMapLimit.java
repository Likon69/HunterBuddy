package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;

public final class McpMapLimit {
    private final JsonObject result;
    private int bytes = 8192;
    private boolean truncated;

    public McpMapLimit(JsonObject result) { this.result = result; }
    public boolean add(JsonArray array, JsonObject value) {
        int size = value.toString().getBytes(StandardCharsets.UTF_8).length + 1;
        if (bytes + size > 256 * 1024) { truncate("map response size limit"); return false; }
        array.add(value);
        bytes += size;
        return true;
    }
    public void truncate(String reason) {
        truncated = true;
        result.addProperty("truncated", true);
        result.addProperty("reason", reason);
    }
    public JsonObject finish() {
        if (!truncated) result.addProperty("truncated", false);
        if (result.toString().getBytes(StandardCharsets.UTF_8).length > 256 * 1024) {
            JsonObject small = new JsonObject();
            small.addProperty("truncated", true);
            small.addProperty("reason", "map metadata size limit");
            return small;
        }
        return result;
    }
}
