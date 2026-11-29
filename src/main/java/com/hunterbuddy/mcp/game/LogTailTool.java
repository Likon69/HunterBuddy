package com.hunterbuddy.mcp.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterLogBuffer;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class LogTailTool implements McpTool {
    private final McpCoords coords;
    public LogTailTool(McpCoords coords) { this.coords = coords; }
    public String name() { return "log_tail"; }
    public String description() { return "Read recent HunterBot log entries. Pass next as since on the next call. Development traces (goal, cluster, window, signal and timing lines) exist only while the hunter-diagnostics setting is on."; }
    public JsonObject inputSchema() {
        return McpInputs.schema(
            "{\"lines\":{\"type\":\"integer\",\"default\":100,\"minimum\":1,\"maximum\":1000},\"contains\":{\"type\":\"string\"},\"since\":{\"type\":\"integer\",\"minimum\":0}}");
    }
    public String call(JsonObject args) {
        McpInputs.only(args, "lines", "contains", "since");
        int lines = (int) McpInputs.integer(args, "lines", 100, 1, 1000);
        long since = McpInputs.integer(args, "since", 0, Long.MAX_VALUE);
        boolean invalidContainsFilter = args.has("contains") && (!args.get("contains").isJsonPrimitive() || !args.getAsJsonPrimitive("contains").isString());
        if (invalidContainsFilter) throw new IllegalArgumentException("contains must be a string");
        String filter = args.has("contains") ? args.get("contains").getAsString() : "";
        HunterLogBuffer buffer = HunterLogBuffer.get();
        JsonArray entries = new JsonArray();
        synchronized (buffer) {
            for (HunterLogBuffer.Entry entry : buffer.tail(lines, filter, since)) {
                JsonObject item = new JsonObject();
                item.addProperty("number", entry.number());
                item.addProperty("time", entry.time());
                item.addProperty("dimension", entry.dimension());
                item.addProperty("text", coords.text(entry.text(), entry.dimension()));
                entries.add(item);
            }
            JsonObject result = new JsonObject();
            result.add("lines", entries);
            result.addProperty("next", buffer.next());
            result.addProperty("first", buffer.first());
            result.addProperty("dropped", buffer.dropped(since));
            return result.toString();
        }
    }
}
