package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpMapRendered;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpMapRequest;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.MinecraftClient;

public final class MapImageTool implements McpTool {
    private static final int MIN_RADIUS = 8;
    private static final int MAX_RADIUS = 100_000;
    private static final int MAX_POINTS = 40;
    private static final int DEFAULT_POINTS = 20;
    private final McpClientThread client;
    private final McpCoords coords;
    private final McpIds ids;
    private final AtomicBoolean busy = new AtomicBoolean();

    public MapImageTool(McpClientThread client, McpCoords coords, McpIds ids) {
        this.client = client;
        this.coords = coords;
        this.ids = ids;
    }

    public String name() { return "map_image"; }

    public String description() {
        return "Render the HunterBot map of a dimension (trails by era, flown route, frontiers, portals, highways, bot, selection and plan) as a PNG file, and list the numbered points drawn on it. "
            + "Read-only: it changes nothing. Open the returned path as an image; the answer gives the chunk rectangle and scale of the picture, the legend, and the points with ids for map_order go_point; "
            + "omit radius for the whole known map, or give 8 to 100000 chunks around the bot or around x and z (relative chunks).";
    }

    public JsonObject inputSchema() {
        return McpInputs.schema("{\"dimension\":{\"type\":\"string\"},\"radius\":{\"type\":\"integer\",\"minimum\":" + MIN_RADIUS + ",\"maximum\":" + MAX_RADIUS + "},"
            + "\"x\":{\"type\":\"integer\"},\"z\":{\"type\":\"integer\"},\"points\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":" + MAX_POINTS + ",\"default\":" + DEFAULT_POINTS + "}}");
    }

    public String call(JsonObject args) throws Exception {
        McpInputs.only(args, "dimension", "radius", "x", "z", "points");
        HunterMcpMapRequest request = request(args);
        if (!busy.compareAndSet(false, true)) throw new IllegalArgumentException("map image busy");
        try {
            HunterMcpMapRendered rendered = client.world(() -> HunterMcpBridge.mapImage(coords, ids, request));
            return rendered.write(MinecraftClient.getInstance().runDirectory.toPath()).toString();
        } finally {
            busy.set(false);
        }
    }

    private static HunterMcpMapRequest request(JsonObject args) {
        if (args.has("x") != args.has("z")) throw new IllegalArgumentException("x and z go together");
        if (args.has("x") && !args.has("radius")) throw new IllegalArgumentException("x and z need a radius");
        OptionalInt radius = args.has("radius") ? OptionalInt.of((int) McpInputs.integer(args, "radius", MIN_RADIUS, MIN_RADIUS, MAX_RADIUS)) : OptionalInt.empty();
        OptionalLong x = args.has("x") ? OptionalLong.of(McpInputs.signed(args, "x")) : OptionalLong.empty();
        OptionalLong z = args.has("z") ? OptionalLong.of(McpInputs.signed(args, "z")) : OptionalLong.empty();
        return new HunterMcpMapRequest(McpInputs.text(args, "dimension", ""), radius, x, z, (int) McpInputs.integer(args, "points", DEFAULT_POINTS, 0, MAX_POINTS));
    }
}
