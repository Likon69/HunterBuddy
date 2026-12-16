package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import meteordevelopment.meteorclient.events.meteor.KeyEvent;
import meteordevelopment.meteorclient.events.meteor.MouseButtonEvent;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.MinecraftClient;

public final class HunterMapKey {
    private final HunterSettings settings;

    public HunterMapKey(HunterSettings settings) { this.settings = settings; }

    @EventHandler(priority = EventPriority.HIGH)
    private void onKey(KeyEvent event) {
        if (event.action == KeyAction.Release && settings.mapKey().matches(true, event.key, event.modifiers)) open();
    }

    @EventHandler(priority = EventPriority.HIGH)
    private void onMouseClick(MouseButtonEvent event) {
        if (event.action == KeyAction.Release && settings.mapKey().matches(false, event.button, 0)) open();
    }

    private void open() {
        if (MinecraftClient.getInstance().currentScreen == null) HunterMapScreen.open();
    }
}
