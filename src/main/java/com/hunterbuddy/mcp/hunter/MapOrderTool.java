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
    public String description() { return "Place an existing map order. x and z are relative integer chunks. Crossing (cross_selection, cross_look) requires confirm=true; cross_look without x and z uses the bot's chunk. go_point takes the map point id; forget_point takes the map point id and forgets one point; forget_selected forgets the points of the selection; forget_visible and forget_explored take x, z (relative chunks) and radius (blocks) and require confirm=true (forget_explored also needs the bot stopped). add_visit and remove_visit take x, z (relative chunks) and dimension: with a line in that dimension or the other one the point goes to the line as an order (added or removed during the flight), otherwise it is stored for the next line (a stored cell is not checked against the corridor here; the launch logs LINE_VISIT_REFUSED if it is outside). The answer is visit=queued (an order, nothing applied yet) or visit=stored; the real result is in the journal: LINE_VISIT_ADDED, LINE_VISIT_REMOVED or LINE_VISIT_REFUSED. land stops the bot safely on the ground."; }
    public JsonObject inputSchema() { return McpInputs.schema(
        "{\"kind\":{\"type\":\"string\",\"enum\":[\"follow_selection\",\"cross_selection\",\"go_cell\",\"cross_look\",\"cancel\",\"forget_point\",\"go_point\",\"forget_selected\",\"forget_visible\",\"forget_explored\",\"add_visit\",\"remove_visit\",\"land\"]},\"dimension\":{\"type\":\"string\"},\"x\":{\"type\":\"integer\"},\"z\":{\"type\":\"integer\"},\"id\":{\"type\":\"string\"},\"radius\":{\"type\":\"integer\"},\"confirm\":{\"type\":\"boolean\"}}"
        ); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "kind", "dimension", "x", "z", "id", "radius", "confirm");
        String kind = McpInputs.text(args, "kind", null);
        if (!List.of("follow_selection", "cross_selection", "go_cell", "cross_look", "cancel",
            "forget_point", "go_point", "forget_selected", "forget_visible", "forget_explored", "add_visit", "remove_visit", "land").contains(kind)) throw new IllegalArgumentException("unknown map order");
        boolean crossingUnconfirmed = ((kind.equals("cross_selection") || kind.equals("cross_look") || kind.startsWith("forget_") && !kind.equals("forget_point")) && (!args.has("confirm")
            || !args.get("confirm").isJsonPrimitive() || !args.getAsJsonPrimitive("confirm").isBoolean() || !args.get("confirm").getAsBoolean()));
        if (crossingUnconfirmed) throw new IllegalArgumentException("crossing requires confirm=true");
        if ((kind.equals("go_cell") || kind.equals("forget_visible") || kind.equals("forget_explored") || kind.equals("add_visit") || kind.equals("remove_visit")) && (!args.has("x") || !args.has("z"))) throw new IllegalArgumentException("relative x and z required");
        if (kind.equals("cross_look") && args.has("x") != args.has("z")) throw new IllegalArgumentException("relative x and z required together");
        boolean here = kind.equals("cross_look") && !args.has("x");
        String dimension = McpInputs.text(args, "dimension", "");
        long x = McpInputs.signed(args, "x");
        long z = McpInputs.signed(args, "z");
        String id = McpInputs.text(args, "id", "");
        long radius = McpInputs.integer(args, "radius", 0, 0, 1_000_000);
        return client.world(() -> HunterMcpBridge.order(coords, ids, dimension, kind, x, z, here, id, radius).toString());
    }
}
