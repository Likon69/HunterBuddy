package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.function.Supplier;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.MinecraftClient;

public final class HunterHud {
    private final HunterSettings settings;
    private final Supplier<List<String>> lines;

    public HunterHud(HunterSettings settings, Supplier<List<String>> lines) {
        this.settings = settings;
        this.lines = lines;
    }

    @EventHandler
    private void render(Render2DEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!settings.hud() || client.world == null || client.player == null || client.options.hudHidden) return;
        TextRenderer renderer = TextRenderer.get();
        renderer.begin();
        try {
            double y = settings.integer("hud-y");
            for (String line : lines.get()) {
                renderer.render(line, settings.integer("hud-x"), y, new Color(210, 235, 255), true);
                y += renderer.getHeight() + 2;
            }
        } finally {
            renderer.end();
        }
    }
}
