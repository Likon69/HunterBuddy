package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;

final class HunterAtlasPixels implements HunterAtlasCanvas.Surface {
    private final DrawContext context;
    private final HunterAtlasData.Bounds screen;
    private final HunterAtlasTerrainTexture terrain;

    HunterAtlasPixels(DrawContext context, HunterAtlasData.Bounds screen, HunterAtlasTerrainTexture terrain) {
        this.context = context;
        this.screen = screen;
        this.terrain = terrain;
    }

    @Override
    public boolean terrain(HunterAtlasCanvas.View view, List<HunterAtlasTerrainTile.Rect> rects) {
        if (terrain == null || context == null) return false;
        terrain.draw(context, view, rects);
        return true;
    }

    @Override
    public void box(int left, int top, int right, int bottom, int color) {
        context.fill(left, top, right, bottom, color);
    }

    @Override
    public void area(double x, double y, double width, double height, double rotation, int color) {
        if (context == null) return;
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        try {
            matrices.translate((float) x, (float) y);
            matrices.rotate((float) rotation);
            matrices.scale((float) width, (float) height);
            context.fill(0, 0, 1, 1, color);
        } finally { matrices.popMatrix(); }
    }

    @Override
    public void text(int x, int y, String text, int color) {
        if (context != null) context.drawTextWithShadow(net.minecraft.client.MinecraftClient.getInstance().textRenderer, text, x, y, color);
    }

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
        for (int sample = 0; sample <= samples; sample++) {
            if (dashed && (sample + skipped) / HunterAtlasCanvas.DASH_PIXELS % 2 != 0) continue;
            int x = (int) Math.round(part[0] + dx * sample / samples);
            int y = (int) Math.round(part[1] + dy * sample / samples);
            if (inside(x, y)) box(x - grow, y - grow, x + width + grow, y + width + grow, color);
        }
    }

    private boolean inside(int x, int y) {
        return x >= screen.minX() && x <= screen.maxX() && y >= screen.minZ() && y <= screen.maxZ();
    }
}
