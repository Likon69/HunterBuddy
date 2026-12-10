package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapNumberedPoints;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpMapPoints;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapRemote;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.function.IntSupplier;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class MapScreenTool implements McpTool {
    private final McpClientThread client;
    private static final int POINT_LIMIT = 60;
    private final McpIds ids;
    private final IntSupplier maxRadius;
    public MapScreenTool(McpClientThread client, McpIds ids, IntSupplier maxRadius) { this.client = client; this.ids = ids; this.maxRadius = maxRadius; }
    public String name() { return "map_screen"; }
    public String description() { return "Show the HunterBot map on the game screen. open shows it following the bot, close hides it, zoom_in and zoom_out change the zoom one step with the view kept on the bot, show_nether and show_overworld switch the open map to that dimension and recentre on the bot, points lists the numbered badges on screen with the id to give map_order go_point, focus with n centres and zooms on the badge numbered n, look with cell (A1 to H5, the grid shown on the map) centres the view on that cell, zoom_cell centres on the cell and zooms one step, pan with dir (left, right, up, down) moves the view half a screen, center returns the view to the bot, point with cell puts a portal visit point on the trail closest to the centre inside that cell (not-trail-in-cell if none), unpoint removes the visit point closest to the centre of that cell (no-point-in-cell if none); look, pan and zoom_cell refuse with too-far when the new centre would be beyond the radius. open numbers the badges. The visible radius never exceeds the radius set in the MCP module. Returns open, the visible radius in chunks and the dimension shown."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"action\":{\"type\":\"string\",\"enum\":[\"open\",\"close\",\"zoom_in\",\"zoom_out\",\"show_nether\",\"show_overworld\",\"points\",\"focus\",\"look\",\"pan\",\"zoom_cell\",\"center\",\"point\",\"unpoint\"]},\"n\":{\"type\":\"integer\",\"minimum\":1},\"cell\":{\"type\":\"string\"},\"dir\":{\"type\":\"string\",\"enum\":[\"left\",\"right\",\"up\",\"down\"]}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "action", "n", "cell", "dir");
        String action = McpInputs.text(args, "action", null);
        if (!List.of("open", "close", "zoom_in", "zoom_out", "show_nether", "show_overworld", "points", "focus", "look", "pan", "zoom_cell", "center", "point", "unpoint").contains(action)) throw new IllegalArgumentException("action must be open, close, zoom_in, zoom_out, show_nether, show_overworld, points, focus, look, pan, zoom_cell, center, point or unpoint");
        if (args.has("n") != action.equals("focus")) throw new IllegalArgumentException("n is required by focus and accepted only there");
        if (args.has("cell") != List.of("look", "zoom_cell", "point", "unpoint").contains(action)) throw new IllegalArgumentException("cell is required by look, zoom_cell, point and unpoint and accepted only there");
        if (args.has("dir") != action.equals("pan")) throw new IllegalArgumentException("dir is required by pan and accepted only there");
        String cell = McpInputs.text(args, "cell", "");
        String dir = McpInputs.text(args, "dir", "");
        int number = (int) McpInputs.integer(args, "n", 0, 1, 100000);
        return client.world(() -> {
            if (action.equals("points")) return points();
            int limit = maxRadius.getAsInt();
            HunterMapRemote.Answer answer = switch (action) {
                case "open" -> HunterMapRemote.open(limit);
                case "close" -> HunterMapRemote.close();
                case "zoom_in" -> HunterMapRemote.zoom(1, limit);
                case "focus" -> HunterMapRemote.focus(number, limit);
                case "look" -> HunterMapRemote.look(cell, limit);
                case "pan" -> HunterMapRemote.pan(dir, limit);
                case "zoom_cell" -> HunterMapRemote.zoomCell(cell, limit);
                case "point" -> HunterMapRemote.point(cell);
                case "unpoint" -> HunterMapRemote.unpoint(cell);
                case "center" -> HunterMapRemote.zoom(0, limit);
                case "show_nether" -> HunterMapRemote.show(HunterDimension.NETHER, limit);
                case "show_overworld" -> HunterMapRemote.show(HunterDimension.OVERWORLD, limit);
                default -> HunterMapRemote.zoom(-1, limit);
            };
            JsonObject result = new JsonObject();
            result.addProperty("open", answer.open());
            if (answer.open()) { result.addProperty("radius_chunks", answer.radiusChunks()); result.addProperty("dimension", answer.dimension()); }
            if (!answer.reason().isEmpty()) result.addProperty("reason", answer.reason());
            return result.toString();
        });
    }

    private String points() {
        HunterMapNumberedPoints.Listing listing = HunterMapRemote.points(HunterMcpMapPoints::listed, POINT_LIMIT);
        JsonObject result = new JsonObject();
        result.addProperty("open", listing != null);
        if (listing == null) { result.addProperty("reason", "map-not-open"); return result.toString(); }
        JsonArray array = new JsonArray();
        for (HunterMapNumberedPoints.Point point : listing.points()) {
            JsonObject item = new JsonObject();
            item.addProperty("n", point.number());
            item.addProperty("label", point.label());
            if (point.markId() != null) item.addProperty("id", ids.encode(listing.scope(), point.markId()));
            item.addProperty("dx", tenths(point.dx()));
            item.addProperty("dz", tenths(point.dz()));
            item.addProperty("distanceChunks", tenths(point.distance()));
            array.add(item);
        }
        result.add("points", array);
        result.addProperty("more", listing.more());
        return result.toString();
    }

    private static double tenths(double value) { return Math.round(value * 10) / 10.0; }
}
