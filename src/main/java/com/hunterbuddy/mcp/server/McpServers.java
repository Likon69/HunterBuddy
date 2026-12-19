package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import com.hunterbuddy.mcp.game.McpScreens;

public final class McpServers {
    private final McpConnectPolicy policy;
    private final Supplier<String> allowed;
    public McpServers(McpConnectPolicy policy, Supplier<String> allowed) { this.policy = policy; this.allowed = allowed; }
    public JsonObject connect(JsonObject args) {
        McpInputs.only(args, "address");
        var mc = Minecraft.getInstance();
        String address = policy.authorize(McpInputs.text(args, "address", null), allowed.get(), McpScreens.label(mc), mc.level != null);
        ServerList servers = new ServerList(mc);
        servers.load();
        ServerData info = select(address, servers);
        ConnectScreen.startConnecting(mc.gui.screen(), mc, ServerAddress.parseString(info.ip), info, false, null);
        JsonObject result = state(mc);
        result.addProperty("serverKey", info.ip);
        return result;
    }
    static ServerData select(String address, ServerList servers) {
        String target = McpConnectPolicy.canonical(address);
        for (int i = 0; i < servers.size(); i++) {
            ServerData entry = servers.get(i);
            try { if (McpConnectPolicy.canonical(entry.ip).equals(target)) return entry; }
            catch (IllegalArgumentException ignored) {}
        }
        return new ServerData("MCP", address, ServerData.Type.OTHER);
    }
    public JsonObject disconnect() {
        var mc = Minecraft.getInstance();
        if (mc.level == null) throw new IllegalArgumentException("no world open");
        var parent = mc.gui.screen() == null ? new PauseScreen(true) : mc.gui.screen();
        mc.getReportingContext().draftReportHandled(mc, parent, () -> mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE), true);
        return state(mc);
    }
    private static JsonObject state(Minecraft client) {
        JsonObject result = new JsonObject(); result.addProperty("state", "requested"); result.addProperty("screen", McpScreens.label(client));
            result.addProperty("worldOpen", client.level != null); return result;
    }
}
