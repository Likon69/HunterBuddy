package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.List;

final class HunterEntryBand {
    private static final int MAX_REACH_CHUNKS = 64;
    private final HunterTrailMap.View view;
    private final double width;
    private final int lastIndex;
    private final List<Segment> segments = new ArrayList<>();

    private record Segment(HunterGroundPoint from, HunterGroundPoint to, int index) {}

    HunterEntryBand(HunterTrailMap.View view, List<Long> line, double width) {
        this.view = view;
        this.width = width;
        lastIndex = line.size() - 1;
        HunterGroundPoint cap = HunterPolyline.point(line.getLast());
        double reach = MAX_REACH_CHUNKS + width;
        for (int i = 1; i < line.size(); i++) {
            HunterGroundPoint from = HunterPolyline.point(line.get(i - 1));
            HunterGroundPoint to = HunterPolyline.point(line.get(i));
            if (Math.max(from.x(), to.x()) < cap.x() - reach || Math.min(from.x(), to.x()) > cap.x() + reach
                || Math.max(from.z(), to.z()) < cap.z() - reach || Math.min(from.z(), to.z()) > cap.z() + reach) continue;
            segments.add(new Segment(from, to, i - 1));
        }
    }

    boolean contains(long cell) {
        HunterGroundPoint point = HunterPolyline.point(cell);
        double distance = Double.POSITIVE_INFINITY;
        double cursor = 0;
        double footX = 0;
        double footZ = 0;
        for (Segment segment : segments) {
            double dx = segment.to().x() - segment.from().x();
            double dz = segment.to().z() - segment.from().z();
            double square = dx * dx + dz * dz;
            double fraction = square == 0 ? 0 : Math.clamp(((point.x() - segment.from().x()) * dx
                + (point.z() - segment.from().z()) * dz) / square, 0, 1);
            double x = segment.from().x() + dx * fraction;
            double z = segment.from().z() + dz * fraction;
            double candidate = Math.hypot(point.x() - x, point.z() - z);
            if (candidate >= distance) continue;
            distance = candidate;
            cursor = segment.index() + fraction;
            footX = x;
            footZ = z;
        }
        if (cursor >= lastIndex - 1e-6 || distance > width) return false;
        int steps = Math.max(1, (int) Math.ceil(distance * 4));
        long previous = cell;
        for (int i = 0; i <= steps; i++) {
            double fraction = i / (double) steps;
            long sample = HunterCell.key((int) Math.floor(point.x() + (footX - point.x()) * fraction),
                (int) Math.floor(point.z() + (footZ - point.z()) * fraction));
            if (!view.knowledge(sample).trail() || !view.exclusions().allowedStep(previous, sample)) return false;
            previous = sample;
        }
        return true;
    }
}
