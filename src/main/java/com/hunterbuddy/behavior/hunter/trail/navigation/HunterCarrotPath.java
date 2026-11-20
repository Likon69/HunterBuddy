package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;

public final class HunterCarrotPath {
    private HunterCarrotPath() {}

    static List<HunterGroundPoint> straight(HunterGroundPoint from, double direction, double distance) {
        return List.of(from, new HunterGroundPoint(from.x() + Math.cos(direction) * distance, from.z() + Math.sin(direction) * distance));
    }

    static List<HunterGroundPoint> within(List<HunterGroundPoint> path, double distance) {
        return length(path) <= distance ? path : upTo(path, distance);
    }

    static double length(List<HunterGroundPoint> path) {
        double total = 0;
        for (int i = 1; i < path.size(); i++) total += path.get(i - 1).distanceTo(path.get(i));
        return total;
    }

    public static double distance(List<HunterGroundPoint> path, HunterGroundPoint point) {
        double best = path.getFirst().distanceTo(point);
        for (int i = 1; i < path.size(); i++) best = Math.min(best, distance(path.get(i - 1), path.get(i), point));
        return best;
    }

    private static double distance(HunterGroundPoint a, HunterGroundPoint b, HunterGroundPoint point) {
        double dx = b.x() - a.x(), dz = b.z() - a.z();
        double square = dx * dx + dz * dz;
        double t = square == 0 ? 0 : Math.clamp(((point.x() - a.x()) * dx + (point.z() - a.z()) * dz) / square, 0, 1);
        return Math.hypot(point.x() - a.x() - t * dx, point.z() - a.z() - t * dz);
    }

    static List<HunterGroundPoint> upTo(List<HunterGroundPoint> path, double distance) {
        List<HunterGroundPoint> kept = new ArrayList<>(List.of(path.getFirst()));
        double travelled = 0;
        for (int i = 1; i < path.size(); i++) {
            double leg = path.get(i - 1).distanceTo(path.get(i));
            if (leg > 0 && travelled + leg >= distance) return endingInside(kept, path.get(i - 1), path.get(i), distance - travelled);
            kept.add(path.get(i));
            travelled += leg;
        }
        return endingBeyond(kept, distance - travelled);
    }

    private static List<HunterGroundPoint> endingInside(List<HunterGroundPoint> kept, HunterGroundPoint from, HunterGroundPoint to, double along) {
        double fraction = along / from.distanceTo(to);
        kept.add(new HunterGroundPoint(from.x() + (to.x() - from.x()) * fraction, from.z() + (to.z() - from.z()) * fraction));
        return kept;
    }

    private static List<HunterGroundPoint> endingBeyond(List<HunterGroundPoint> kept, double remaining) {
        for (int i = kept.size() - 1; i > 0; i--) {
            double leg = kept.get(i - 1).distanceTo(kept.get(i));
            if (leg > 0) return extended(kept, kept.get(i - 1), kept.get(i), remaining / leg);
        }
        return List.of();
    }

    private static List<HunterGroundPoint> extended(List<HunterGroundPoint> kept, HunterGroundPoint from, HunterGroundPoint to, double legs) {
        kept.add(new HunterGroundPoint(to.x() + (to.x() - from.x()) * legs, to.z() + (to.z() - from.z()) * legs));
        return kept;
    }
}
