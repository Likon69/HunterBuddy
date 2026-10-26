package com.hunterbuddy.behavior.hunter;

import java.util.List;
import net.minecraft.client.gui.DrawContext;

final class HunterAtlasCanvas {
    private static final int FOLLOWED = 0xff36ff70;
    private static final int ROUTE = 0xff85daff;
    private static final int CROSSING = 0xffc69bff;
    private static final int OVERLAY_ALPHA = 0x99000000;
    private static final int MARK_PIXELS = 3;
    private static final int HOVER_PIXELS = 6;
    private static final int DASH_PIXELS = 5;
    private static final double HUE_DIVISOR = 65536;
    private final DrawContext context;
    private final View view;
    private final HunterGroundPoint mouse;
    private Hover hover;
    private double closest = HOVER_PIXELS;

    enum Layer { PRIMARY, OVERLAY }
    private enum Pattern { SOLID, DASHED }
    record View(HunterGroundPoint center, double scale, HunterAtlasData.Bounds screen) {}
    record Segment(double x1, double y1, double x2, double y2) {}
    private record Stroke(int color, int width, Pattern pattern) {}
    record Hover(HunterAtlasData.Line line, String state) {}

    HunterAtlasCanvas(DrawContext context, View view, HunterGroundPoint mouse) {
        this.context = context;
        this.view = view;
        this.mouse = mouse;
    }

    Hover hover() { return hover; }

    void draw(HunterAtlas atlas, double factor, Layer layer) {
        HunterAtlasData.Bounds screen = view.screen();
        HunterAtlasData.Bounds bounds = new HunterAtlasData.Bounds(
            (view.center().x() - (screen.maxX() - screen.minX()) / 2 / view.scale()) / factor,
            (view.center().z() - (screen.maxZ() - screen.minZ()) / 2 / view.scale()) / factor,
            (view.center().x() + (screen.maxX() - screen.minX()) / 2 / view.scale()) / factor,
            (view.center().z() + (screen.maxZ() - screen.minZ()) / 2 / view.scale()) / factor);
        int detail = 0;
        while (detail + 1 < HunterAtlasData.DETAIL_CHUNKS.length && HunterAtlasData.DETAIL_CHUNKS[detail + 1] * view.scale() * factor <= 1) detail++;
        for (HunterAtlasData.Tile tile : atlas.view(bounds)) {
            for (HunterAtlasData.Line line : tile.lines().values()) {
                Stroke stroke = stroke(line, atlas.followed(), layer);
                for (List<Long> path : line.levels().get(Math.min(detail, line.levels().size() - 1))) polyline(path, factor, stroke);
                if (line.kind() == HunterAtlasData.Kind.BRANCH) inspect(line, factor, atlas.followed());
            }
            for (HunterAtlasData.Mark mark : tile.marks().values().stream().sorted(java.util.Comparator.comparingInt(mark -> mark.marker() == HunterAtlasData.Marker.USER_PORTAL ? 1 : 0)).toList()) mark(mark, factor, layer);
        }
    }

    void player(HunterGroundPoint point, double direction) {
        HunterGroundPoint screen = point(point.x(), point.z());
        double dx = Math.cos(direction);
        double dy = Math.sin(direction);
        double x = screen.x();
        double y = screen.z();
        Stroke stroke = new Stroke(0xffffffff, 2, Pattern.SOLID);
        raster(new Segment(x + dx * 7, y + dy * 7, x - dx * 4 - dy * 4, y - dy * 4 + dx * 4), stroke);
        raster(new Segment(x + dx * 7, y + dy * 7, x - dx * 4 + dy * 4, y - dy * 4 - dx * 4), stroke);
        raster(new Segment(x - dx * 4 - dy * 4, y - dy * 4 + dx * 4, x - dx * 4 + dy * 4, y - dy * 4 - dx * 4), stroke);
    }

    private void polyline(List<Long> path, double factor, Stroke stroke) {
        for (int i = 1; i < path.size(); i++) raster(segment(path.get(i - 1), path.get(i), factor), stroke);
    }

    private void inspect(HunterAtlasData.Line line, double factor, String followed) {
        for (List<Long> path : line.levels().getFirst()) for (int i = 1; i < path.size(); i++) {
            Segment segment = segment(path.get(i - 1), path.get(i), factor);
            double dx = segment.x2() - segment.x1();
            double dy = segment.y2() - segment.y1();
            double square = dx * dx + dy * dy;
            double t = square == 0 ? 0 : Math.clamp(((mouse.x() - segment.x1()) * dx + (mouse.z() - segment.y1()) * dy) / square, 0, 1);
            double distance = Math.hypot(mouse.x() - segment.x1() - t * dx, mouse.z() - segment.y1() - t * dy);
            if (distance < closest) {
                closest = distance;
                hover = new Hover(line, line.id().equals(followed) ? "following" : switch (line.summary().state()) {
                    case KNOWN -> "known";
                    case CLOSED -> "finished";
                    case FRONTIER -> "frontier";
                });
            }
        }
    }

    private void mark(HunterAtlasData.Mark mark, double factor, Layer layer) {
        HunterGroundPoint point = point((HunterCell.x(mark.cell()) + .5) * factor, (HunterCell.z(mark.cell()) + .5) * factor);
        int x = (int) Math.round(point.x());
        int y = (int) Math.round(point.z());
        int color = color(mark.marker().color, layer);
        int size = mark.marker() == HunterAtlasData.Marker.JUNCTION ? 1 : MARK_PIXELS;
        switch (mark.marker()) {
            case USER_PORTAL -> {
                context.fill(x - size, y - size, x + size + 1, y - size + 1, color);
                context.fill(x - size, y + size, x + size + 1, y + size + 1, color);
                context.fill(x - size, y - size, x - size + 1, y + size + 1, color);
                context.fill(x + size, y - size, x + size + 1, y + size + 1, color);
            }
            case CHECK -> {
                context.fill(x - size, y, x + size + 1, y + 1, color);
                context.fill(x, y - size, x + 1, y + size + 1, color);
            }
            default -> context.fill(x - size, y - size, x + size + 1, y + size + 1, color);
        }
    }

    private Stroke stroke(HunterAtlasData.Line line, String followed, Layer layer) {
        int width = 1;
        int color = switch (line.kind()) {
            case ROUTE -> ROUTE;
            case CROSSING -> CROSSING;
            case BRANCH -> java.awt.Color.HSBtoRGB((float) ((line.id().hashCode() & 0xffff) / HUE_DIVISOR), .55f, .95f);
        };
        if (line.kind() == HunterAtlasData.Kind.BRANCH && line.id().equals(followed)) { color = FOLLOWED; width = 3; }
        return new Stroke(color(color, layer), width, layer == Layer.OVERLAY || line.kind() == HunterAtlasData.Kind.CROSSING ? Pattern.DASHED : Pattern.SOLID);
    }

    private static int color(int color, Layer layer) { return layer == Layer.OVERLAY ? color & 0x00ffffff | OVERLAY_ALPHA : color; }

    private Segment segment(long from, long to, double factor) {
        HunterGroundPoint a = point((HunterCell.x(from) + .5) * factor, (HunterCell.z(from) + .5) * factor);
        HunterGroundPoint b = point((HunterCell.x(to) + .5) * factor, (HunterCell.z(to) + .5) * factor);
        return new Segment(a.x(), a.z(), b.x(), b.z());
    }

    private HunterGroundPoint point(double x, double z) {
        return new HunterGroundPoint((view.screen().minX() + view.screen().maxX()) / 2 + (x - view.center().x()) * view.scale(),
            (view.screen().minZ() + view.screen().maxZ()) / 2 + (z - view.center().z()) * view.scale());
    }

    private void raster(Segment segment, Stroke stroke) {
        double dx = segment.x2() - segment.x1();
        double dy = segment.y2() - segment.y1();
        double length = Math.max(Math.abs(dx), Math.abs(dy));
        if (length < 1) return;
        int samples = (int) Math.ceil(length);
        for (int sample = 0; sample <= samples; sample++) {
            if (stroke.pattern() == Pattern.DASHED && sample / DASH_PIXELS % 2 != 0) continue;
            int x = (int) Math.round(segment.x1() + dx * sample / samples);
            int y = (int) Math.round(segment.y1() + dy * sample / samples);
            if (x < view.screen().minX() || x > view.screen().maxX() || y < view.screen().minZ() || y > view.screen().maxZ()) continue;
            context.fill(x, y, x + stroke.width(), y + stroke.width(), stroke.color());
        }
    }
}
