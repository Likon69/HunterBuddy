package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import com.hunterbuddy.mcp.server.McpBuild;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class BootStatusTool implements McpTool {
    private final McpClientThread client;
    private final McpBuild build;
    private final McpCoords coords;
    private final long started = System.currentTimeMillis();

    public BootStatusTool(McpClientThread client, McpBuild build) { this(client, build, new McpCoords()); }
    public BootStatusTool(McpClientThread client, McpBuild build, McpCoords coords) { this.client = client; this.build = build; this.coords = coords; }
    public String name() { return "boot_status"; }
    public String description() { return "Read build, instance and MCP uptime, including at the main menu."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args);
        return client.call(() -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            JsonObject result = build.json();
            result.addProperty("instance", instanceName(mc.runDirectory.toPath()));
            result.addProperty("startedAt", java.time.Instant.ofEpochMilli(started).toString());
            result.addProperty("uptimeMs", System.currentTimeMillis() - started);
            result.addProperty("worldOpen", mc.world != null);
            result.addProperty("serverKey", com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession.serverOf(mc));
            result.addProperty("dimension", mc.world == null ? null : McpDimension.key(mc.world.getRegistryKey().getValue().toString()));
            McpScreens.describe(result, mc, coords);
            return result.toString();
        });
    }

    static String instanceName(java.nio.file.Path directory) {
        java.nio.file.Path path = directory.toAbsolutePath().normalize();
        String name = path.getFileName() == null ? "unknown" : path.getFileName().toString();
        boolean minecraftDirectory = ((name.equalsIgnoreCase("minecraft") || name.equalsIgnoreCase(".minecraft")) && path.getParent() != null
            && path.getParent().getFileName() != null);
        if (minecraftDirectory) return path.getParent().getFileName().toString();
        return name;
    }
}
