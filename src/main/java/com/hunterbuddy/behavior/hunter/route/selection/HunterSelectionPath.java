package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.List;

final class HunterSelectionPath {
    record Flight(int vertex, double heading, List<HunterGroundPoint> path, boolean finished, HunterGroundPoint start, double remaining) {}

    static final int WINDOW = 5;

    private HunterSelectionPath() {}

    static Flight ahead(List<Long> line, int vertex, HunterGroundPoint player, double distance) {
        if (line.size() < 2) throw new IllegalArgumentException("selected branch path is incomplete");
        int at = Math.clamp(vertex, 0, line.size() - 1);
        double cursor;
        while (true) {
            int end = Math.min(line.size(), at + WINDOW);
            cursor = at + HunterPolyline.project(line.subList(at, end), player).cursor();
            if (cursor < end - 1 || end == line.size()) break;
            at = end - 1;
        }
        at = (int) cursor;
        if (at == line.size() - 1) return new Flight(at, Double.NaN, List.of(player), true, player, 0);
        HunterGroundPoint start = HunterPolyline.at(line, cursor);
        HunterGroundPoint origin = start;
        HunterGroundPoint next = HunterPolyline.point(line.get(at + 1));
        double heading = Math.atan2(next.z() - start.z(), next.x() - start.x());
        List<HunterGroundPoint> path = new ArrayList<>(List.of(player));
        double remaining = distance;
        for (int i = at + 1; i < line.size(); i++) {
            HunterGroundPoint end = HunterPolyline.point(line.get(i));
            double length = start.distanceTo(end);
            if (length >= remaining && length > 0) {
                double fraction = remaining / length;
                path.add(new HunterGroundPoint(start.x() + (end.x() - start.x()) * fraction, start.z() + (end.z() - start.z()) * fraction));
                break;
            }
            path.add(end);
            remaining -= length;
            start = end;
        }
        double remainingLine = origin.distanceTo(next) + HunterPolyline.length(line.subList(at + 1, line.size()));
        return new Flight(at, heading, List.copyOf(path), false, origin, remainingLine);
    }
}
