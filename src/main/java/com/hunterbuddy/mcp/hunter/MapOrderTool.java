package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import java.util.List;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class MapOrderTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    private final McpIds ids;
    public MapOrderTool(McpClientThread client, McpCoords coords, McpIds ids) { this.client = client; this.coords = coords; this.ids = ids; }
    public String name() { return "map_order"; }
    public String description() { return "Place an existing map order. x and z are relative integer chunks. Crossing requires confirm=true. land stops the bot safely on the ground."; }
    public JsonObject inputSchema() { return McpInputs.schema(
        "{\"kind\":{\"type\":\"string\",\"enum\":[\"follow_selection\",\"cross_selection\",\"go_cell\",\"cross_here\",\"cancel\",\"forget_point\",\"land\"]},\"dimension\":{\"type\":\"string\"},\"x\":{\"type\":\"integer\"},\"z\":{\"type\":\"integer\"},\"id\":{\"type\":\"string\"},\"confirm\":{\"type\":\"boolean\"}}"
        ); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "kind", "dimension", "x", "z", "id", "confirm");
        String kind = McpInputs.text(args, "kind", null);
        if (!List.of("follow_selection", "cross_selection", "go_cell", "cross_here", "cancel",
            "forget_point", "land").contains(kind)) throw new IllegalArgumentException("unknown map order");
        boolean crossingUnconfirmed = ((kind.equals("cross_selection") || kind.equals("cross_here")) && (!args.has("confirm")
            || !args.get("confirm").isJsonPrimitive() || !args.getAsJsonPrimitive("confirm").isBoolean() || !args.get("confirm").getAsBoolean()));
        if (crossingUnconfirmed) throw new IllegalArgumentException("crossing requires confirm=true");
        if ((kind.equals("go_cell") || kind.equals("cross_here")) && (!args.has("x") || !args.has("z"))) throw new IllegalArgumentException("relative x and z required");
        String dimension = McpInputs.text(args, "dimension", "");
        long x = McpInputs.signed(args, "x");
        long z = McpInputs.signed(args, "z");
        String id = McpInputs.text(args, "id", "");
        return client.world(() -> HunterMcpBridge.order(coords, ids, dimension, kind, x, z, id).toString());
    }
}
