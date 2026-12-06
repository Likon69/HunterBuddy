package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterLineFit;
import java.util.ArrayList;
import java.util.List;

public final class HunterPolyline {
    private static final double SIMPLIFY_CHUNKS = 1;
    private static final int TANGENT_TAIL_MAX = 16;
    private static final int TANGENT_TAIL_MIN = 6;
    private HunterPolyline() {}

    public static double length(List<Long> line) {
        double length = 0;
        for (int i = 1; i < line.size(); i++) length += distance(line.get(i - 1), line.get(i));
        return length;
    }

    public static double distance(long a, long b) {
        return Math.hypot(HunterCell.x(a) - HunterCell.x(b), HunterCell.z(a) - HunterCell.z(b));
    }

    public static List<Long> simplify(List<Long> line) { return simplify(line, SIMPLIFY_CHUNKS); }

    public static List<Long> simplify(List<Long> line, double tolerance) {
        if (line.size() < 3) return List.copyOf(line);
        long a = line.getFirst();
        long b = line.getLast();
        List<Long> baseline = List.of(a, b);
        double maximum = 0;
        int split = 0;
        for (int i = 1; i + 1 < line.size(); i++) {
            long cell = line.get(i);
            double offset = project(baseline, point(cell)).distance();
            if (offset > maximum) { maximum = offset; split = i; }
        }
        if (maximum <= tolerance) return List.of(a, b);
        List<Long> result = new ArrayList<>(simplify(line.subList(0, split + 1), tolerance));
        result.removeLast();
        result.addAll(simplify(line.subList(split, line.size()), tolerance));
        return List.copyOf(result);
    }

    public record Projection(double cursor, double distance) {}

    public static HunterGroundPoint point(long cell) { return new HunterGroundPoint(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5); }

    public static HunterGroundPoint at(List<Long> line, double cursor) {
        int from = Math.clamp((int) cursor, 0, line.size() - 1);
        int to = Math.min(from + 1, line.size() - 1);
        double fraction = Math.clamp(cursor - from, 0, 1);
        HunterGroundPoint a = point(line.get(from));
        HunterGroundPoint b = point(line.get(to));
        return new HunterGroundPoint(a.x() + (b.x() - a.x()) * fraction, a.z() + (b.z() - a.z()) * fraction);
    }

    public static Projection project(List<Long> line, HunterGroundPoint point) {
        Projection best = new Projection(0, Double.POSITIVE_INFINITY);
        for (int i = 1; i < line.size(); i++) {
            HunterGroundPoint a = point(line.get(i - 1));
            HunterGroundPoint b = point(line.get(i));
            double dx = b.x() - a.x();
            double dz = b.z() - a.z();
            double square = dx * dx + dz * dz;
            double t = square == 0 ? 0 : Math.clamp(((point.x() - a.x()) * dx + (point.z() - a.z()) * dz) / square, 0, 1);
            double distance = Math.hypot(point.x() - a.x() - t * dx, point.z() - a.z() - t * dz);
            if (distance < best.distance()) best = new Projection(i - 1 + t, distance);
        }
        return best;
    }

    public static double startTangent(List<Long> line) { return tangent(line.subList(0, Math.min(line.size(), TANGENT_TAIL_MIN))); }

    public static double tangent(List<Long> line) {
        if (line.size() < 2) return Double.NaN;
        List<Long> simple = simplify(line);
        int start = line.lastIndexOf(simple.get(simple.size() - 2));
        int from = Math.min(Math.max(start, line.size() - TANGENT_TAIL_MAX), Math.max(0, line.size() - TANGENT_TAIL_MIN));
        List<Long> tail = line.subList(from, line.size());
        long a = tail.getFirst();
        long b = tail.getLast();
        boolean vertical = Math.abs(HunterCell.z(b) - HunterCell.z(a)) > Math.abs(HunterCell.x(b) - HunterCell.x(a));
        double direction = axis(tail, vertical);
        if (Math.cos(direction) * (HunterCell.x(b) - HunterCell.x(a)) + Math.sin(direction) * (HunterCell.z(b) - HunterCell.z(a)) < 0) direction += Math.PI;
        return Math.IEEEremainder(direction, 2 * Math.PI);
    }

    public static double axis(List<Long> cells, boolean vertical) {
        List<Double> slopes = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) for (int j = i + 1; j < cells.size(); j++) {
            double dx = HunterCell.x(cells.get(j)) - HunterCell.x(cells.get(i));
            double dz = HunterCell.z(cells.get(j)) - HunterCell.z(cells.get(i));
            double denominator = vertical ? dz : dx;
            if (denominator != 0) slopes.add((vertical ? dx : dz) / denominator);
        }
        double slope = slopes.isEmpty() ? 0 : HunterLineFit.median(slopes);
        return vertical ? Math.atan2(1, slope) : Math.atan2(slope, 1);
    }
}
