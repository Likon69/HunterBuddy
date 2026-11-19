package com.hunterbuddy.mcp;

import com.google.gson.JsonObject;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.world.ClientWorld;

public final class McpServers {
    private final McpConnectPolicy policy;
    private final Supplier<String> allowed;
    public McpServers(McpConnectPolicy policy, Supplier<String> allowed) { this.policy = policy; this.allowed = allowed; }
    public JsonObject connect(JsonObject args) {
        McpInputs.only(args, "address");
        var mc = MinecraftClient.getInstance();
        String address = policy.authorize(McpInputs.text(args, "address", null), allowed.get(), McpScreens.label(mc), mc.world != null);
        ServerInfo info = new ServerInfo("MCP", address, ServerInfo.ServerType.OTHER);
        ConnectScreen.connect(mc.currentScreen, mc, ServerAddress.parse(address), info, false, null);
        return state(mc);
    }
    public JsonObject disconnect() {
        var mc = MinecraftClient.getInstance();
        if (mc.world == null) throw new IllegalArgumentException("no world open");
        var parent = mc.currentScreen == null ? new GameMenuScreen(true) : mc.currentScreen;
        mc.getAbuseReportContext().tryShowDraftScreen(mc, parent, () -> mc.disconnect(ClientWorld.QUITTING_MULTIPLAYER_TEXT), true);
        return state(mc);
    }
    private static JsonObject state(MinecraftClient client) {
        JsonObject result = new JsonObject(); result.addProperty("state", "requested"); result.addProperty("screen", McpScreens.label(client)); result.addProperty("worldOpen", client.world != null); return result;
    }
}
