package com.hunterbuddy.hud;

import com.hunterbuddy.modules.messenger.ui.Pointer;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.events.meteor.MouseScrollEvent;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screen.ChatScreen;
import org.lwjgl.glfw.GLFW;

public final class HunterJournalInput {
    private HunterJournalInput() {
    }

    @EventHandler
    private static void onClick(MouseClickEvent event) {
        HunterJournalHud hud = target();
        if (hud == null) return;

        double px = Pointer.x();
        double py = Pointer.y();
        if (!hud.contains(px, py)) return;

        event.cancel();
        if (event.action == KeyAction.Press && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) hud.click(px, py);
    }

    @EventHandler
    private static void onScroll(MouseScrollEvent event) {
        HunterJournalHud hud = target();
        if (hud == null || !hud.contains(Pointer.x(), Pointer.y())) return;

        event.cancel();
        hud.scroll(event.value);
    }

    private static HunterJournalHud target() {
        return MeteorClient.mc.currentScreen instanceof ChatScreen ? HunterJournalHud.find() : null;
    }
}
