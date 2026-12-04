package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapScreen;
import com.hunterbuddy.behavior.hunter.map.xaero.HunterXaeroView;
import java.util.List;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class MapXaeroTool implements McpTool {
    private final McpClientThread client;
    public MapXaeroTool(McpClientThread client) { this.client = client; }
    public String name() { return "map_xaero"; }
    public String description() { return "The Open in Xaero button of the HunterBot map. open (the HunterBot map must be on screen) opens the XaeroPlus map centred on the point the HunterBot map looks at, in the dimension it displays, at Xaero's default zoom; close returns to the HunterBot map with its centre, zoom and selection kept. Creates no waypoint, no order and no selection, and does not need the module on."; }
    public JsonObject inputSchema() { return McpInputs.schema("{\"action\":{\"type\":\"string\",\"enum\":[\"open\",\"close\"]}}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "action");
        String action = McpInputs.text(args, "action", null);
        if (!List.of("open", "close").contains(action)) throw new IllegalArgumentException("action must be open or close");
        return client.world(() -> {
            JsonObject result = new JsonObject();
            if (action.equals("open")) result.addProperty("xaero", HunterMapScreen.openInXaeroFromMcp());
            else result.addProperty("xaero", HunterXaeroView.instance().close().reason());
            return result.toString();
        });
    }
}
