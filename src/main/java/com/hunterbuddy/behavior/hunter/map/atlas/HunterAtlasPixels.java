package com.hunterbuddy.behavior.hunter.map.atlas;

import net.minecraft.util.math.RotationAxis;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

final class HunterAtlasPixels implements HunterAtlasCanvas.Surface {
    private final DrawContext context;
    private final TextRenderer text;
    private final HunterAtlasData.Bounds screen;
    private final HunterAtlasTerrainTexture terrain;

    HunterAtlasPixels(DrawContext context, TextRenderer text, HunterAtlasData.Bounds screen, HunterAtlasTerrainTexture terrain) {
        this.context = context;
        this.text = text;
        this.screen = screen;
        this.terrain = terrain;
    }

    @Override
    public boolean terrain(HunterAtlasCanvas.View view, HunterAtlasTerrain data) {
        if (terrain == null || context == null) return false;
        terrain.draw(context, view, data);
        return true;
    }

    @Override
    public void overlays(HunterAtlasCanvas.View view, HunterAtlasOverlayLayers layers, HunterAtlasData.Bounds visible, Consumer<HunterAtlasTerrainTile.Rect> area) {
        if (terrain == null || context == null) HunterAtlasCanvas.Surface.super.overlays(view, layers, visible, area);
        else terrain.drawOverlays(context, view, layers);
    }

    @Override
    public void box(int left, int top, int right, int bottom, int color) {
        context.fill(left, top, right, bottom, color);
    }

    @Override
    public void area(double x, double y, double width, double height, double rotation, int color) {
        if (context == null) return;
        var matrices = context.getMatrices();
        matrices.push();
        try {
            matrices.translate((float) x, (float) y, 0.0f);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotation((float) rotation));
            matrices.scale((float) width, (float) height, 1.0f);
            context.fill(0, 0, 1, 1, color);
        } finally { matrices.pop(); }
    }

    @Override
    public void text(int x, int y, String text, int color) {
        if (context != null) HunterMapFont.draw(context, this.text, text, x, y, color);
    }

    @Override public int textWidth(String text) { return this.text == null ? HunterAtlasCanvas.Surface.super.textWidth(text) : HunterMapFont.width(this.text, text); }

    @Override public int textHeight() { return text == null ? HunterAtlasCanvas.Surface.super.textHeight() : HunterMapFont.height(text); }

    @Override
    public void line(HunterAtlasCanvas.Segment segment, int color, int width, int grow, boolean dashed) {
        List<double[]> visible = new ArrayList<>(1);
        HunterHighways.clip(visible, screen.minX(), screen.minZ(), screen.maxX(), screen.maxZ(), segment.x1(), segment.y1(), segment.x2(), segment.y2());
        if (visible.isEmpty()) return;
        double[] part = visible.getFirst();
        int skipped = (int) Math.round(Math.max(Math.abs(part[0] - segment.x1()), Math.abs(part[1] - segment.y1())));
        double dx = part[2] - part[0];
        double dy = part[3] - part[1];
        double length = Math.max(Math.abs(dx), Math.abs(dy));
        if (length < 1) return;
        int samples = (int) Math.ceil(length);
        boolean alongX = Math.abs(dx) >= Math.abs(dy);
        boolean open = false;
        int runX = 0, runY = 0, runEnd = 0;
        for (int sample = 0; sample <= samples; sample++) {
            boolean skippedDash = dashed && (sample + skipped) / HunterAtlasCanvas.DASH_PIXELS % 2 != 0;
            int x = (int) Math.round(part[0] + dx * sample / samples);
            int y = (int) Math.round(part[1] + dy * sample / samples);
            boolean drawn = !skippedDash && inside(x, y);
            if (open && drawn && !dashed && (alongX ? y == runY : x == runX)) {
                runEnd = alongX ? x : y;
                continue;
            }
            if (open) run(runX, runY, runEnd, alongX, color, width, grow);
            open = drawn;
            if (drawn) {
                runX = x;
                runY = y;
                runEnd = alongX ? x : y;
            }
            if (drawn && dashed) {
                run(runX, runY, runEnd, alongX, color, width, grow);
                open = false;
            }
        }
        if (open) run(runX, runY, runEnd, alongX, color, width, grow);
    }

    private void run(int startX, int startY, int end, boolean alongX, int color, int width, int grow) {
        int lowX = alongX ? Math.min(startX, end) : startX;
        int highX = alongX ? Math.max(startX, end) : startX;
        int lowY = alongX ? startY : Math.min(startY, end);
        int highY = alongX ? startY : Math.max(startY, end);
        box(lowX - grow, lowY - grow, highX + width + grow, highY + width + grow, color);
    }

    private boolean inside(int x, int y) {
        return x >= screen.minX() && x <= screen.maxX() && y >= screen.minZ() && y <= screen.maxZ();
    }
}
