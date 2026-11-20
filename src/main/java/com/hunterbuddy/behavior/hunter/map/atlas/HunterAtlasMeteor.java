package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

public final class HunterAtlasMeteor implements HunterAtlasCanvas.Surface {
    private final HudRenderer renderer;
    private final HunterAtlasData.Bounds clip;

    public HunterAtlasMeteor(HudRenderer renderer, HunterAtlasData.Bounds clip) {
        this.renderer = renderer;
        this.clip = clip;
    }

    @Override
    public void box(int left, int top, int right, int bottom, int color) {
        double x1 = Math.max(left, clip.minX());
        double y1 = Math.max(top, clip.minZ());
        double x2 = Math.min(right, clip.maxX());
        double y2 = Math.min(bottom, clip.maxZ());
        if (x1 < x2 && y1 < y2) renderer.quad(x1, y1, x2 - x1, y2 - y1, new Color(color));
    }

    @Override
    public void area(double x, double y, double width, double height, double rotation, int color) {
        if (rotation == 0) {
            double left = Math.max(x, clip.minX()), top = Math.max(y, clip.minZ());
            double right = Math.min(x + width, clip.maxX()), bottom = Math.min(y + height, clip.maxZ());
            if (left < right && top < bottom) renderer.quad(left, top, right - left, bottom - top, new Color(color));
            return;
        }
        double wx = Math.cos(rotation) * width, wy = Math.sin(rotation) * width;
        double hx = -Math.sin(rotation) * height, hy = Math.cos(rotation) * height;
        List<HunterGroundPoint> polygon = List.of(new HunterGroundPoint(x, y), new HunterGroundPoint(x + wx, y + wy),
            new HunterGroundPoint(x + wx + hx, y + wy + hy), new HunterGroundPoint(x + hx, y + hy));
        for (int side = 0; side < 4 && !polygon.isEmpty(); side++) polygon = clip(polygon, side);
        if (polygon.size() < 3) return;
        Color paint = new Color(color);
        HunterGroundPoint first = polygon.getFirst();
        for (int at = 2; at < polygon.size(); at++) {
            HunterGroundPoint a = polygon.get(at - 1), b = polygon.get(at);
            renderer.triangle(first.x(), first.z(), a.x(), a.z(), b.x(), b.z(), paint);
        }
    }

    private List<HunterGroundPoint> clip(List<HunterGroundPoint> input, int side) {
        List<HunterGroundPoint> output = new ArrayList<>();
        HunterGroundPoint previous = input.getLast();
        double before = edge(previous, side);
        for (HunterGroundPoint point : input) {
            double after = edge(point, side);
            if ((before >= 0) != (after >= 0)) {
                double fraction = before / (before - after);
                output.add(new HunterGroundPoint(previous.x() + (point.x() - previous.x()) * fraction, previous.z() + (point.z() - previous.z()) * fraction));
            }
            if (after >= 0) output.add(point);
            previous = point;
            before = after;
        }
        return output;
    }

    private double edge(HunterGroundPoint point, int side) {
        return switch (side) {
            case 0 -> point.x() - clip.minX();
            case 1 -> clip.maxX() - point.x();
            case 2 -> point.z() - clip.minZ();
            default -> clip.maxZ() - point.z();
        };
    }

    @Override
    public void text(int x, int y, String text, int color) {
        if (x >= clip.minX() && x + renderer.textWidth(text, true, .65) <= clip.maxX() && y >= clip.minZ() && y + 10 <= clip.maxZ())
            renderer.text(text, x, y, new Color(color), true, .65);
    }

    @Override
    public void line(HunterAtlasCanvas.Segment segment, int color, int width, int grow, boolean dashed) {
        double length = Math.max(Math.abs(segment.x2() - segment.x1()), Math.abs(segment.y2() - segment.y1()));
        if (length == 0) return;
        double thickness = width + 2.0 * grow;
        Color paint = new Color(color);
        if (!dashed) {
            stroke(clipped(segment), thickness, paint);
            return;
        }
        for (double start = 0; start < length; start += 2 * HunterAtlasCanvas.DASH_PIXELS) {
            stroke(clipped(part(segment, start / length, Math.min(length, start + HunterAtlasCanvas.DASH_PIXELS) / length)), thickness, paint);
        }
    }

    private static HunterAtlasCanvas.Segment part(HunterAtlasCanvas.Segment segment, double from, double to) {
        double dx = segment.x2() - segment.x1();
        double dy = segment.y2() - segment.y1();
        return new HunterAtlasCanvas.Segment(segment.x1() + dx * from, segment.y1() + dy * from, segment.x1() + dx * to, segment.y1() + dy * to);
    }

    private void stroke(HunterAtlasCanvas.Segment segment, double thickness, Color color) {
        if (segment == null) return;
        double dx = segment.x2() - segment.x1();
        double dy = segment.y2() - segment.y1();
        double length = Math.hypot(dx, dy);
        if (length == 0) return;
        double nx = -dy * thickness / (2 * length);
        double ny = dx * thickness / (2 * length);
        renderer.triangle(segment.x1() + nx, segment.y1() + ny, segment.x2() + nx, segment.y2() + ny, segment.x1() - nx, segment.y1() - ny, color);
        renderer.triangle(segment.x2() + nx, segment.y2() + ny, segment.x2() - nx, segment.y2() - ny, segment.x1() - nx, segment.y1() - ny, color);
    }

    private HunterAtlasCanvas.Segment clipped(HunterAtlasCanvas.Segment segment) {
        double dx = segment.x2() - segment.x1();
        double dy = segment.y2() - segment.y1();
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {segment.x1() - clip.minX(), clip.maxX() - segment.x1(), segment.y1() - clip.minZ(), clip.maxZ() - segment.y1()};
        double enter = 0;
        double leave = 1;
        for (int side = 0; side < p.length; side++) {
            if (p[side] == 0) {
                if (q[side] < 0) return null;
                continue;
            }
            double at = q[side] / p[side];
            if (p[side] < 0) enter = Math.max(enter, at);
            else leave = Math.min(leave, at);
        }
        return enter > leave ? null : part(segment, enter, leave);
    }
}
