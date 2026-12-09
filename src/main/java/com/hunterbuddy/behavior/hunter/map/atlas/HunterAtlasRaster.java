package com.hunterbuddy.behavior.hunter.map.atlas;

import java.util.Arrays;

public final class HunterAtlasRaster implements HunterAtlasCanvas.Surface {
    private static final int GLYPH_SCALE = 2;
    private static final int GLYPH_GAP = 2;
    private static final int DASH_PIXELS = 5;
    private static final int OPAQUE = 255;
    private final int width;
    private final int height;
    private final int[] pixels;
    private final long deadline;
    private boolean budgeted = true;
    private boolean truncated;

    public HunterAtlasRaster(int width, int height, int background, long deadline) {
        this.width = width;
        this.height = height;
        this.deadline = deadline;
        pixels = new int[width * height];
        Arrays.fill(pixels, background);
    }

    public int width() { return width; }

    public int height() { return height; }

    public int[] pixels() { return pixels; }

    public boolean truncated() { return truncated; }

    public void endBudget() { budgeted = false; }

    private boolean expired() {
        if (!budgeted) return false;
        if (System.nanoTime() > deadline) truncated = true;
        return truncated;
    }

    @Override
    public void box(int left, int top, int right, int bottom, int color) {
        if (!expired()) fill(left, top, right, bottom, color);
    }

    @Override
    public void area(double x, double y, double areaWidth, double areaHeight, double rotation, int color) {
        if (rotation != 0 || expired()) return;
        int left = (int) Math.round(x), top = (int) Math.round(y);
        fill(left, top, Math.max(left + 1, (int) Math.round(x + areaWidth)), Math.max(top + 1, (int) Math.round(y + areaHeight)), color);
    }

    @Override
    public void line(HunterAtlasCanvas.Segment segment, int color, int thickness, int grow, boolean dashed) {
        if (expired()) return;
        double dx = segment.x2() - segment.x1(), dy = segment.y2() - segment.y1();
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy))));
        int size = Math.max(1, thickness + 2 * grow);
        int[] visible = window(segment, steps, size);
        for (int step = visible[0]; step <= visible[1]; step++) {
            if (dashed && step / DASH_PIXELS % 2 == 1) continue;
            stamp(segment.x1() + dx * step / steps, segment.y1() + dy * step / steps, size, color);
        }
    }

    private int[] window(HunterAtlasCanvas.Segment segment, int steps, int margin) {
        double[] range = {0, steps};
        narrow(range, segment.x1(), segment.x2() - segment.x1(), width, steps, margin);
        narrow(range, segment.y1(), segment.y2() - segment.y1(), height, steps, margin);
        return new int[] {Math.max(0, (int) Math.floor(range[0]) - 1), Math.min(steps, (int) Math.ceil(range[1]) + 1)};
    }

    private static void narrow(double[] range, double start, double delta, int limit, int steps, int margin) {
        if (delta == 0) {
            if (start < -margin || start > limit + margin) range[1] = -steps - 2;
            return;
        }
        double entry = (-margin - start) * steps / delta, exit = (limit + margin - start) * steps / delta;
        range[0] = Math.max(range[0], Math.min(entry, exit));
        range[1] = Math.min(range[1], Math.max(entry, exit));
    }

    @Override
    public void text(int x, int y, String text, int color) {
        if (expired()) return;
        for (int index = 0; index < text.length(); index++) glyph(x + index * advance(), y, text.charAt(index), color);
    }

    @Override public int textWidth(String text) { return text.length() * advance(); }

    @Override public int textHeight() { return HunterRasterDigits.HEIGHT * GLYPH_SCALE; }

    private static int advance() { return HunterRasterDigits.WIDTH * GLYPH_SCALE + GLYPH_GAP; }

    private void glyph(int x, int y, char symbol, int color) {
        for (int row = 0; row < HunterRasterDigits.HEIGHT; row++) for (int column = 0; column < HunterRasterDigits.WIDTH; column++) {
            if (!HunterRasterDigits.lit(symbol, column, row)) continue;
            fill(x + column * GLYPH_SCALE, y + row * GLYPH_SCALE, x + (column + 1) * GLYPH_SCALE, y + (row + 1) * GLYPH_SCALE, color);
        }
    }

    private void stamp(double x, double y, int size, int color) {
        int left = (int) Math.round(x - size / 2.0), top = (int) Math.round(y - size / 2.0);
        fill(left, top, left + size, top + size, color);
    }

    private void fill(int left, int top, int right, int bottom, int color) {
        int fromX = Math.max(0, left), toX = Math.min(width, right), toY = Math.min(height, bottom);
        if (fromX >= toX) return;
        for (int row = Math.max(0, top); row < toY; row++) {
            if (color >>> 24 == OPAQUE) Arrays.fill(pixels, row * width + fromX, row * width + toX, color);
            else for (int column = fromX; column < toX; column++) blend(row * width + column, color);
        }
    }

    private void blend(int index, int color) {
        int alpha = color >>> 24;
        if (alpha == OPAQUE) pixels[index] = color;
        else if (alpha > 0) pixels[index] = OPAQUE << 24 | channel(color, pixels[index], alpha, 16) << 16 | channel(color, pixels[index], alpha, 8) << 8 | channel(color, pixels[index], alpha, 0);
    }

    private static int channel(int source, int target, int alpha, int shift) {
        return ((source >> shift & OPAQUE) * alpha + (target >> shift & OPAQUE) * (OPAQUE - alpha)) / OPAQUE;
    }
}
