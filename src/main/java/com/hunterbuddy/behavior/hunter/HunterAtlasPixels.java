package com.hunterbuddy.behavior.hunter;

import net.minecraft.client.gui.DrawContext;

final class HunterAtlasPixels implements HunterAtlasCanvas.Surface {
    private final DrawContext context;
    private final HunterAtlasData.Bounds screen;

    HunterAtlasPixels(DrawContext context, HunterAtlasData.Bounds screen) {
        this.context = context;
        this.screen = screen;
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
        double dx = segment.x2() - segment.x1();
        double dy = segment.y2() - segment.y1();
        double length = Math.max(Math.abs(dx), Math.abs(dy));
        if (length < 1) return;
        int samples = (int) Math.ceil(length);
        for (int sample = 0; sample <= samples; sample++) {
            if (dashed && sample / HunterAtlasCanvas.DASH_PIXELS % 2 != 0) continue;
            int x = (int) Math.round(segment.x1() + dx * sample / samples);
            int y = (int) Math.round(segment.y1() + dy * sample / samples);
            if (inside(x, y)) box(x - grow, y - grow, x + width + grow, y + width + grow, color);
        }
    }

    private boolean inside(int x, int y) {
        return x >= screen.minX() && x <= screen.maxX() && y >= screen.minZ() && y <= screen.maxZ();
    }
}
