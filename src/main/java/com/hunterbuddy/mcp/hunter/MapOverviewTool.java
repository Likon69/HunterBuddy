package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;
import java.util.OptionalInt;

public final class MapOverviewTool implements McpTool {
    private static final int MAX_RADIUS = 1024;
    private final McpClientThread client;
    public MapOverviewTool(McpClientThread client) { this.client = client; }
    public String name() { return "map_overview"; }
    public String description() { return "Read the whole trail map of a dimension as a compact text image, with no coordinates."; }
    public JsonObject inputSchema() {
        return McpInputs.schema("{\"dimension\":{\"type\":\"string\"},\"width\":{\"type\":\"integer\",\"minimum\":32,\"maximum\":160,\"default\":96},"
            + "\"radius\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":" + MAX_RADIUS + "}}");
    }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "dimension", "width", "radius");
        String dimension = McpInputs.text(args, "dimension", "");
        int width = (int) McpInputs.integer(args, "width", 96, 32, 160);
        OptionalInt radius = args.has("radius") ? OptionalInt.of((int) McpInputs.integer(args, "radius", 0, 1, MAX_RADIUS)) : OptionalInt.empty();
        return client.world(() -> render(HunterMcpBridge.overview(dimension, radius), width).toString());
    }

    private static JsonObject render(McpOverviewScene scene, int width) {
        if (scene.paths().isEmpty()) throw new IllegalArgumentException(scene.loading() ? "map loading: retry shortly" : "no trail known in " + scene.dimension());
        McpOverviewImage image = new McpOverviewTrace(scene, width).draw();
        JsonObject result = new JsonObject();
        result.addProperty("dimension", scene.dimension());
        result.addProperty("chunksPerColumn", image.chunksPerColumn());
        result.addProperty("chunksPerRow", image.chunksPerRow());
        result.addProperty("north", "up");
        JsonArray rows = new JsonArray();
        image.rows().forEach(rows::add);
        result.add("rows", rows);
        result.addProperty("legend", McpOverviewTrace.LEGEND);
        image.bot().ifPresent(place -> {
            JsonObject bot = new JsonObject();
            bot.addProperty("column", place.column());
            bot.addProperty("row", place.row());
            bot.addProperty("heading", scene.bot().orElseThrow().heading());
            result.add("bot", bot);
        });
        JsonObject counts = new JsonObject();
        counts.addProperty("branches", scene.branches());
        counts.addProperty("openEnds", scene.openEnds().size());
        counts.addProperty("portals", scene.portals().size());
        counts.addProperty("flownCells", image.flownCells());
        counts.addProperty("branchCells", image.branchCells());
        counts.addProperty("branchCellsFlown", image.branchCellsFlown());
        counts.addProperty("followedCells", image.followedCells());
        counts.addProperty("followedCellsFlown", image.followedCellsFlown());
        result.add("counts", counts);
        result.addProperty("loading", scene.loading());
        result.addProperty("flownPartial", scene.flownPartial());
        return result;
    }
}
