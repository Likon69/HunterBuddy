package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.List;

final class HunterGroupGeometry {
    private static final double PARALLEL_SINE = 1e-3;
    private static final int CELL_CENTER = 8;
    private final HunterGroupRules rules;

    record Point(double x, double z) {}

    HunterGroupGeometry(HunterGroupRules rules) { this.rules = rules; }

    boolean parallel(HunterSegment a, HunterSegment b) {
        return Math.abs(Math.IEEEremainder(a.heading() - b.heading(), Math.PI)) <= rules.headingRadians();
    }

    boolean distinct(HunterSegment a, HunterSegment b) {
        for (long first : a.centerline()) for (long second : b.centerline()) {
            if (Math.hypot(HunterCell.x(first) - HunterCell.x(second), HunterCell.z(first) - HunterCell.z(second)) < rules.separationChunks()) return false;
        }
        return true;
    }

    boolean near(HunterSegment a, HunterSegment b) {
        Point first = middle(a);
        Point second = middle(b);
        return Math.hypot(first.x() - second.x(), first.z() - second.z()) <= rules.distanceBlocks();
    }

    Point crossing(HunterSegment a, HunterSegment b) {
        Point first = middle(a);
        Point second = middle(b);
        double firstX = Math.cos(a.heading());
        double firstZ = Math.sin(a.heading());
        double secondX = Math.cos(b.heading());
        double secondZ = Math.sin(b.heading());
        double denominator = firstX * secondZ - firstZ * secondX;
        if (Math.abs(denominator) < PARALLEL_SINE) return null;
        double along = ((second.x() - first.x()) * secondZ - (second.z() - first.z()) * secondX) / denominator;
        Point meeting = new Point(first.x() + along * firstX, first.z() + along * firstZ);
        return within(meeting, a.centerline()) && within(meeting, b.centerline()) ? meeting : null;
    }

    static Point middle(HunterSegment segment) {
        long cell = segment.centerline().get(segment.centerline().size() / 2);
        return new Point(HunterCell.x(cell) * 16.0 + CELL_CENTER, HunterCell.z(cell) * 16.0 + CELL_CENTER);
    }

    private boolean within(Point meeting, List<Long> centerline) {
        for (long cell : centerline) {
            if (Math.hypot(HunterCell.x(cell) * 16.0 + CELL_CENTER - meeting.x(), HunterCell.z(cell) * 16.0 + CELL_CENTER - meeting.z())
                <= rules.distanceBlocks()) return true;
        }
        return false;
    }
}
