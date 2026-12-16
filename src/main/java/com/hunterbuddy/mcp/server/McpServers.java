package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import com.hunterbuddy.mcp.game.McpScreens;
import com.hunterbuddy.modules.mixin.accessors.GameMenuScreenAccessor;

public final class McpServers {
    private final McpConnectPolicy policy;
    private final Supplier<String> allowed;
    public McpServers(McpConnectPolicy policy, Supplier<String> allowed) { this.policy = policy; this.allowed = allowed; }
    public JsonObject connect(JsonObject args) {
        McpInputs.only(args, "address");
        var mc = MinecraftClient.getInstance();
        String address = policy.authorize(McpInputs.text(args, "address", null), allowed.get(), McpScreens.label(mc), mc.world != null);
        ServerList servers = new ServerList(mc);
        servers.loadFile();
        ServerInfo info = select(address, servers);
        ConnectScreen.connect(mc.currentScreen, mc, ServerAddress.parse(info.address), info, false, null);
        JsonObject result = state(mc);
        result.addProperty("serverKey", info.address);
        return result;
    }
    static ServerInfo select(String address, ServerList servers) {
        String target = McpConnectPolicy.canonical(address);
        for (int i = 0; i < servers.size(); i++) {
            ServerInfo entry = servers.get(i);
            try { if (McpConnectPolicy.canonical(entry.address).equals(target)) return entry; }
            catch (IllegalArgumentException ignored) {}
        }
        return new ServerInfo("MCP", address, ServerInfo.ServerType.OTHER);
    }
    public JsonObject disconnect() {
        var mc = MinecraftClient.getInstance();
        if (mc.world == null) throw new IllegalArgumentException("no world open");
        var parent = mc.currentScreen == null ? new GameMenuScreen(true) : mc.currentScreen;
        mc.getAbuseReportContext().tryShowDraftScreen(mc, parent, () -> ((GameMenuScreenAccessor) new GameMenuScreen(true)).hb$disconnect(), true);
        return state(mc);
    }
    private static JsonObject state(MinecraftClient client) {
        JsonObject result = new JsonObject(); result.addProperty("state", "requested"); result.addProperty("screen", McpScreens.label(client));
            result.addProperty("worldOpen", client.world != null); return result;
    }
}
