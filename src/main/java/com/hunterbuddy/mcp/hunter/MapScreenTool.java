package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapRemote;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.function.IntSupplier;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class MapScreenTool implements McpTool {
    private final McpClientThread client;
    private final IntSupplier maxRadius;
    public MapScreenTool(McpClientThread client, IntSupplier maxRadius) { this.client = client; this.maxRadius = maxRadius; }
    public String name() { return "map_screen"; }
    public String description() { return "Show the HunterBot map on the game screen. open shows it following the bot, close hides it, zoom_in and zoom_out change the zoom one step with the view kept on the bot, show_nether and show_overworld switch the open map to that dimension and recentre on the bot. The visible radius never exceeds the radius set in the MCP module. Returns open, the visible radius in chunks and the dimension shown."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"action\":{\"type\":\"string\",\"enum\":[\"open\",\"close\",\"zoom_in\",\"zoom_out\",\"show_nether\",\"show_overworld\"]}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "action");
        String action = McpInputs.text(args, "action", null);
        if (!List.of("open", "close", "zoom_in", "zoom_out", "show_nether", "show_overworld").contains(action)) throw new IllegalArgumentException("action must be open, close, zoom_in, zoom_out, show_nether or show_overworld");
        return client.world(() -> {
            int limit = maxRadius.getAsInt();
            HunterMapRemote.Answer answer = switch (action) {
                case "open" -> HunterMapRemote.open(limit);
                case "close" -> HunterMapRemote.close();
                case "zoom_in" -> HunterMapRemote.zoom(1, limit);
                case "show_nether" -> HunterMapRemote.show(HunterDimension.NETHER, limit);
                case "show_overworld" -> HunterMapRemote.show(HunterDimension.OVERWORLD, limit);
                default -> HunterMapRemote.zoom(-1, limit);
            };
            JsonObject result = new JsonObject();
            result.addProperty("open", answer.open());
            if (answer.open()) { result.addProperty("radius_chunks", answer.radiusChunks()); result.addProperty("dimension", answer.dimension()); }
            else if (!answer.reason().isEmpty()) result.addProperty("reason", answer.reason());
            return result.toString();
        });
    }
}
