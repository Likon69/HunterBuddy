package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.client.MinecraftClient;

public final class HunterMapRemote {
    public record Answer(boolean open, int radiusChunks, String reason, String dimension) {}

    private HunterMapRemote() {}

    public static Answer open(int maxRadiusChunks) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return new Answer(false, 0, "no-player", "");
        if (client.currentScreen == null) HunterMapScreen.open();
        if (!(client.currentScreen instanceof HunterMapScreen screen)) return new Answer(false, 0, "another-screen-open", "");
        return zoomed(screen, 0, maxRadiusChunks);
    }

    public static Answer zoom(int direction, int maxRadiusChunks) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen screen)) return new Answer(false, 0, "map-not-open", "");
        return zoomed(screen, direction, maxRadiusChunks);
    }

    public static Answer show(HunterDimension dimension, int maxRadiusChunks) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen screen)) return new Answer(false, 0, "map-not-open", "");
        screen.showDimension(dimension, maxRadiusChunks);
        return new Answer(true, screen.radiusChunks(), "", screen.dimensionLabel());
    }

    public static Answer close() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof HunterMapScreen)) return new Answer(false, 0, "map-not-open", "");
        client.setScreen(null);
        return new Answer(false, 0, "closed", "");
    }

    private static Answer zoomed(HunterMapScreen screen, int direction, int maxRadiusChunks) {
        screen.showBot(direction, maxRadiusChunks);
        return new Answer(true, screen.radiusChunks(), "", screen.dimensionLabel());
    }
}
