package com.hunterbuddy.mcp.game;

import com.google.gson.JsonObject;
import com.hunterbuddy.modules.mixin.accessors.DisconnectedScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

public final class McpScreens {
    private McpScreens() {}
    public static String label(Minecraft client) {
        return label(client.gui.screen() == null ? null : client.gui.screen().getClass(), client.level != null, client.gui.overlay() != null);
    }
    static String label(Class<?> screen, boolean worldOpen, boolean overlay) {
        if (worldOpen) return "game";
        if (overlay) return "other";
        if (screen != null && TitleScreen.class.isAssignableFrom(screen)) return "title";
        if (screen != null && JoinMultiplayerScreen.class.isAssignableFrom(screen)) return "multiplayer";
        if (screen != null && ConnectScreen.class.isAssignableFrom(screen)) return "connecting";
        if (screen != null && DisconnectedScreen.class.isAssignableFrom(screen)) return "disconnected";
        return "other";
    }
    public static void describe(JsonObject result, Minecraft client, McpCoords coords) {
        result.addProperty("screen", label(client));
        if (client.gui.screen() instanceof DisconnectedScreen screen) {
            String reason = ((DisconnectedScreenAccessor) screen).hunterbuddy$getDisconnectionInfo().reason().getString();
            result.addProperty("reason", reason(coords, reason));
        }
    }
    static String reason(McpCoords coords, String text) { return coords.relativeCopy().text(text, "unknown"); }
}
