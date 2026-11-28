package com.hunterbuddy.behavior.hunter.map.atlas;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

public final class HunterAtlasMeteor implements HunterAtlasCanvas.Surface {
    public interface Text {
        double width(String text);
        void draw(int x, int y, String text, int color);
    }
    private static final int COLOR_CACHE_LIMIT = 128;
    private static final int LABEL_HEIGHT = 10;
    private final HudRenderer renderer;
    private final HunterAtlasPolygon polygon = new HunterAtlasPolygon();
    private final HunterAtlasStroke stroke = new HunterAtlasStroke();
    private HunterAtlasData.Bounds clip;
    private final Text text;
    private final Int2ObjectOpenHashMap<Color> colors = new Int2ObjectOpenHashMap<>();

    public HunterAtlasMeteor(HudRenderer renderer, HunterAtlasData.Bounds clip, Text text) {
        this.renderer = renderer;
        this.clip = clip;
        this.text = text;
    }

    public void clip(HunterAtlasData.Bounds clip) { this.clip = clip; }

    private Color paint(int packed) {
        Color known = colors.get(packed);
        if (known != null) return known;
        Color created = new Color(packed);
        if (colors.size() < COLOR_CACHE_LIMIT) colors.put(packed, created);
        return created;
    }

    @Override public int terrainColor(HunterAtlasCellKind kind, int color) { return kind.minimapColor(color); }

    @Override
    public void box(int left, int top, int right, int bottom, int color) {
        double x1 = Math.max(left, clip.minX());
        double y1 = Math.max(top, clip.minZ());
        double x2 = Math.min(right, clip.maxX());
        double y2 = Math.min(bottom, clip.maxZ());
        if (x1 < x2 && y1 < y2) renderer.quad(x1, y1, x2 - x1, y2 - y1, paint(color));
    }

    @Override
    public void area(double x, double y, double width, double height, double rotation, int color) {
        if (rotation == 0) {
            double left = Math.max(x, clip.minX()), top = Math.max(y, clip.minZ());
            double right = Math.min(x + width, clip.maxX()), bottom = Math.min(y + height, clip.maxZ());
            if (left < right && top < bottom) renderer.quad(left, top, right - left, bottom - top, paint(color));
            return;
        }
        double wx = Math.cos(rotation) * width, wy = Math.sin(rotation) * width;
        double hx = -Math.sin(rotation) * height, hy = Math.cos(rotation) * height;
        polygon.clear();
        polygon.add(x, y);
        polygon.add(x + wx, y + wy);
        polygon.add(x + wx + hx, y + wy + hy);
        polygon.add(x + hx, y + hy);
        polygon.clip(clip);
        if (polygon.size() < 3) return;
        Color paint = paint(color);
        for (int at = 2; at < polygon.size(); at++) renderer.triangle(polygon.x(0), polygon.y(0),
            polygon.x(at - 1), polygon.y(at - 1), polygon.x(at), polygon.y(at), paint);
    }

    @Override
    public void text(int x, int y, String text, int color) {
        if (x >= clip.minX() && x + this.text.width(text) <= clip.maxX() && y >= clip.minZ() && y + LABEL_HEIGHT <= clip.maxZ())
            this.text.draw(x, y, text, color);
    }

    @Override
    public void solid(HunterAtlasStroke source, int color, int width) {
        stroke.place(source.x1(), source.y1(), source.x2(), source.y2());
        boolean visible = stroke.clip(clip);
        if (visible) stroke(width, paint(color));
    }

    @Override
    public void line(HunterAtlasCanvas.Segment segment, int color, int width, int grow, boolean dashed) {
        double dx = segment.x2() - segment.x1(), dy = segment.y2() - segment.y1();
        double length = Math.max(Math.abs(dx), Math.abs(dy));
        if (length == 0) return;
        double thickness = width + 2.0 * grow;
        Color paint = paint(color);
        if (!dashed) {
            stroke.place(segment.x1(), segment.y1(), segment.x2(), segment.y2());
            boolean visible = stroke.clip(clip);
            if (visible) stroke(thickness, paint);
            return;
        }
        for (double start = 0; start < length; start += 2 * HunterAtlasCanvas.DASH_PIXELS) {
            double from = start / length, to = Math.min(length, start + HunterAtlasCanvas.DASH_PIXELS) / length;
            stroke.place(segment.x1() + dx * from, segment.y1() + dy * from, segment.x1() + dx * to, segment.y1() + dy * to);
            boolean visible = stroke.clip(clip);
            if (visible) stroke(thickness, paint);
        }
    }

    private void stroke(double thickness, Color color) {
        double dx = stroke.x2() - stroke.x1(), dy = stroke.y2() - stroke.y1();
        double length = Math.hypot(dx, dy);
        if (length == 0) return;
        double nx = -dy * thickness / (2 * length), ny = dx * thickness / (2 * length);
        renderer.triangle(stroke.x1() + nx, stroke.y1() + ny, stroke.x2() + nx, stroke.y2() + ny, stroke.x1() - nx, stroke.y1() - ny, color);
        renderer.triangle(stroke.x2() + nx, stroke.y2() + ny, stroke.x2() - nx, stroke.y2() - ny, stroke.x1() - nx, stroke.y1() - ny, color);
    }
}
