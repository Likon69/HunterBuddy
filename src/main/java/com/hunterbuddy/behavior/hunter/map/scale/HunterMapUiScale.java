package com.hunterbuddy.behavior.hunter.map.scale;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

public final class HunterMapUiScale {
    public static final double MIN = 1;
    public static final double MAX = 3;
    public static final double STEP = 0.25;
    private static volatile DoubleSupplier chosen = () -> MIN;
    private static volatile DoubleConsumer keep = value -> {};

    public record Metrics(int framebufferWidth, int framebufferHeight, int gameScale, double uiScale) {
        public static Metrics now() {
            Window window = MinecraftClient.getInstance().getWindow();
            return new Metrics(window.getFramebufferWidth(), window.getFramebufferHeight(), (int) window.getScaleFactor(), chosen());
        }

        public int width() { return (int) Math.ceil(framebufferWidth / uiScale); }

        public int height() { return (int) Math.ceil(framebufferHeight / uiScale); }

        public double toVirtual(double game) { return game * gameScale / uiScale; }

        public float drawScale() { return (float) uiScale / gameScale; }
    }

    private HunterMapUiScale() {}

    public static void bind(DoubleSupplier source, DoubleConsumer sink) {
        chosen = source;
        keep = sink;
    }

    public static void smaller() { keep.accept(Math.clamp(chosen() - STEP, MIN, MAX)); }

    public static void larger() { keep.accept(Math.clamp(chosen() + STEP, MIN, MAX)); }

    public static double chosen() { return Math.clamp(chosen.getAsDouble(), MIN, MAX); }
}
