package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class HunterPauseTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    private final BooleanSupplier gliding;
    private final Supplier<String> pause;
    public HunterPauseTool(McpClientThread client, McpCoords coords) {
        this(client, coords, () -> MinecraftClient.getInstance().player.isGliding(),
            () -> HunterMcpBridge.pause(true, coords).toString());
    }
    HunterPauseTool(McpClientThread client, McpCoords coords, BooleanSupplier gliding, Supplier<String> pause) {
        this.client = client; this.coords = coords; this.gliding = gliding; this.pause = pause;
    }
    public String name() { return "hunter_pause"; }
    public String description() { return "Pause HunterBot through the map pause control."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args);
        return client.world(() -> {
            if (gliding.getAsBoolean()) throw new IllegalArgumentException("pause refused while gliding: land first or use hunter_toggle");
            return pause.get();
        });
    }
}
