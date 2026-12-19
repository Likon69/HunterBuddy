package com.hunterbuddy.gui.theme;

import meteordevelopment.meteorclient.renderer.text.TextRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class HbScreenText implements TextRenderer {
    private final HbTypography typography;
    private final HbMetrics metrics;
    private final Color readable = new Color();
    private double alpha = 1;
    private double scale = 1;
    private GuiGraphicsExtractor graphics;
    private boolean building;
    private boolean started;

    HbScreenText(HbTypography typography, HbMetrics metrics) {
        this.typography = typography;
        this.metrics = metrics;
    }

    private double ratio() {
        return metrics.meteorTextHeight() / typography.baseHeight(false);
    }

    @Override
    public void setAlpha(double alpha) {
        this.alpha = alpha;
    }

    @Override
    public void begin(GuiGraphicsExtractor graphics, double scale, boolean scaleOnly, boolean big) {
        if (building) throw new IllegalStateException("Theme text rendering is already active.");
        this.scale = scale;
        this.graphics = graphics;
        building = true;
        started = false;
    }

    @Override
    public double getWidth(String text, int length, boolean shadow) {
        TextRenderer font = typography.font(false);
        if (started) return font.getWidth(text, length, shadow);
        double width = font.getWidth(text, length, shadow) * ratio();
        return building ? width * scale : width;
    }

    @Override
    public double getHeight(boolean shadow) {
        return metrics.meteorTextHeight() * (building ? scale : 1);
    }

    @Override
    public double render(String text, double x, double y, Color color, boolean shadow) {
        if (text.isEmpty()) return x;
        if (!building) throw new IllegalStateException("Theme text rendering is not active.");
        TextRenderer font = typography.font(false);
        if (!started) {
            font.begin(graphics, scale * ratio());
            started = true;
        }
        font.setAlpha(alpha);
        double result = font.render(text, x, y, HbDraw.textColor(readable, color), shadow);
        return result;
    }

    @Override
    public boolean isBuilding() {
        return building;
    }

    @Override
    public void end() {
        if (!building) throw new IllegalStateException("Theme text rendering is not active.");
        graphics = null;
        if (started) typography.font(false).end();
        started = false;
        building = false;
    }
}
