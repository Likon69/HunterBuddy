package com.hunterbuddy.behavior.hunter.map.scale;

import java.util.function.IntSupplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

public final class HunterMapUiScale {
    public static final int MIN = 1;
    public static final int MAX = 3;
    private static volatile IntSupplier chosen = () -> MIN;

    public record Metrics(int framebufferWidth, int framebufferHeight, int gameScale, int uiScale) {
        public static Metrics now() {
            Window window = MinecraftClient.getInstance().getWindow();
            return new Metrics(window.getFramebufferWidth(), window.getFramebufferHeight(), window.getScaleFactor(), chosen());
        }

        public int width() { return Math.ceilDiv(framebufferWidth, uiScale); }

        public int height() { return Math.ceilDiv(framebufferHeight, uiScale); }

        public double toVirtual(double game) { return game * gameScale / uiScale; }

        public float drawScale() { return (float) uiScale / gameScale; }
    }

    private HunterMapUiScale() {}

    public static void bind(IntSupplier source) { chosen = source; }

    public static int chosen() { return Math.clamp(chosen.getAsInt(), MIN, MAX); }
}
