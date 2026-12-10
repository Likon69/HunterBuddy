package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.Predicate;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import net.minecraft.client.MinecraftClient;

public final class HunterMapRemote {
    public record Answer(boolean open, int radiusChunks, String reason, String dimension) {}

    private HunterMapRemote() {}

    public static Answer open(int maxRadiusChunks) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return new Answer(false, 0, "no-player", "");
        if (client.currentScreen == null) HunterMapScreen.open();
        if (!(client.currentScreen instanceof HunterMapScreen screen)) return new Answer(false, 0, "another-screen-open", "");
        screen.numberBadges(true);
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

    public static Answer focus(int number, int maxRadiusChunks) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen screen)) return new Answer(false, 0, "map-not-open", "");
        if (!screen.focusNumber(number, maxRadiusChunks)) return new Answer(false, 0, "unknown-number", "");
        return new Answer(true, screen.radiusChunks(), "", screen.dimensionLabel());
    }

    public static HunterMapNumberedPoints.Listing points(Predicate<HunterAtlasData.Marker> acceptable, int limit) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !(client.currentScreen instanceof HunterMapScreen screen)) return null;
        return screen.numberedPoints(acceptable, limit);
    }

    public static Answer look(String cell, int maxRadiusChunks) { return viewed(screen -> screen.lookCell(cell, maxRadiusChunks)); }

    public static Answer zoomCell(String cell, int maxRadiusChunks) { return viewed(screen -> screen.zoomCell(cell, maxRadiusChunks)); }

    public static String cellName(String cell) { return HunterMapGrid.parse(cell).map(HunterMapGrid.Cell::name).orElse(null); }

    public static Answer point(String cell) { return viewed(screen -> screen.pointCell(cell)); }

    public static Answer unpoint(String cell) { return viewed(screen -> screen.unpointCell(cell)); }

    public static Answer pan(String direction, int maxRadiusChunks) { return viewed(screen -> screen.panView(direction, maxRadiusChunks)); }

    private static Answer viewed(java.util.function.Function<HunterMapScreen, String> command) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen screen)) return new Answer(false, 0, "map-not-open", "");
        String refusal = command.apply(screen);
        return new Answer(true, screen.radiusChunks(), refusal == null ? "" : refusal, screen.dimensionLabel());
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
