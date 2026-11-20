package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import com.hunterbuddy.modules.mixin.accessors.DisconnectedScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;

public final class McpScreens {
    private McpScreens() {}
    public static String label(MinecraftClient client) {
        return label(client.currentScreen == null ? null : client.currentScreen.getClass(), client.world != null, client.getOverlay() != null);
    }
    static String label(Class<?> screen, boolean worldOpen, boolean overlay) {
        if (worldOpen) return "game";
        if (overlay) return "other";
        if (screen != null && TitleScreen.class.isAssignableFrom(screen)) return "title";
        if (screen != null && MultiplayerScreen.class.isAssignableFrom(screen)) return "multiplayer";
        if (screen != null && ConnectScreen.class.isAssignableFrom(screen)) return "connecting";
        if (screen != null && DisconnectedScreen.class.isAssignableFrom(screen)) return "disconnected";
        return "other";
    }
    public static void describe(JsonObject result, MinecraftClient client, McpCoords coords) {
        result.addProperty("screen", label(client));
        if (client.currentScreen instanceof DisconnectedScreen screen) {
            String reason = ((DisconnectedScreenAccessor) screen).hunterbuddy$getDisconnectionInfo().reason().getString();
            result.addProperty("reason", reason(coords, reason));
        }
    }
    static String reason(McpCoords coords, String text) { return coords.relativeCopy().text(text, "unknown"); }
}
