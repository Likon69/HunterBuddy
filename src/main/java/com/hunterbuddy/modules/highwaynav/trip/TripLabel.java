package com.hunterbuddy.modules.highwaynav.trip;

import com.hunterbuddy.modules.highwaynav.xaero.TempWaypoint;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.utils.render.NametagUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.gui.DrawContext;
import org.joml.Vector3d;

final class TripLabel {
    private static final double LABEL_LIFT = 2.0;
    private static final double SCALE = 1.0;
    private static final long WINDOW_TICKS = 100;
    private static final double TICKS_PER_SECOND = 20.0;
    private static final int PADDING = 2;
    private static final int TEXT_HEIGHT = 8;
    private static final int BACKGROUND = new Color(0, 0, 0, 150).getPacked();
    private static final int TEXT = new Color(255, 255, 255, 255).getPacked();
    private static final String UNKNOWN = "...";

    private record Sample(long tick, double x, double z) {}

    private final Deque<Sample> samples = new ArrayDeque<>();
    private double remaining;

    void update(double remainingBlocks, long tick, double x, double z) {
        remaining = remainingBlocks;
        samples.addLast(new Sample(tick, x, z));
        while (samples.size() > 1 && tick - samples.peekFirst().tick() > WINDOW_TICKS) samples.removeFirst();
    }

    void clear() {
        samples.clear();
        remaining = 0;
    }

    void render(Render2DEvent event, TempWaypoint waypoint) {
        Vector3d screen = new Vector3d(waypoint.x(), waypoint.y() + LABEL_LIFT, waypoint.z());
        if (!NametagUtils.to2D(screen, SCALE)) return;
        draw(event.drawContext, screen, text());
    }

    private String text() {
        double speed = speed();
        String time = speed > 0 ? duration((int) Math.round(remaining / speed)) : UNKNOWN;
        return distance(remaining) + " - " + time;
    }

    private double speed() {
        if (samples.size() < 2) return 0;
        Sample first = samples.peekFirst();
        Sample last = samples.peekLast();
        double seconds = (last.tick() - first.tick()) / TICKS_PER_SECOND;
        return seconds <= 0 ? 0 : Math.hypot(last.x() - first.x(), last.z() - first.z()) / seconds;
    }

    private static String distance(double blocks) {
        return blocks >= 1000.0 ? String.format(Locale.ROOT, "%.1f km", blocks / 1000.0) : String.format(Locale.ROOT, "%.0f m", blocks);
    }

    private static String duration(int seconds) {
        if (seconds >= 3600) return String.format(Locale.ROOT, "%dh %02dm", seconds / 3600, (seconds % 3600) / 60);
        if (seconds >= 60) return String.format(Locale.ROOT, "%dm %02ds", seconds / 60, seconds % 60);
        return seconds + "s";
    }

    private static void draw(DrawContext context, Vector3d screen, String text) {
        int width = MeteorClient.mc.textRenderer.getWidth(text);
        NametagUtils.begin(screen, context);
        context.fill(-width / 2 - PADDING, -PADDING, width / 2 + PADDING, TEXT_HEIGHT + PADDING, BACKGROUND);
        context.drawText(MeteorClient.mc.textRenderer, text, -width / 2, 0, TEXT, true);
        NametagUtils.end(context);
    }
}
