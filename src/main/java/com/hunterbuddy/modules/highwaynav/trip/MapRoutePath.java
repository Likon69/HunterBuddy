package com.hunterbuddy.modules.highwaynav.trip;

import com.hunterbuddy.modules.highwaynav.network.Vec2d;
import com.hunterbuddy.modules.highwaynav.route.HighwayRouter;
import com.hunterbuddy.modules.highwaynav.route.Plan;
import com.hunterbuddy.modules.highwaynav.route.Route;
import com.hunterbuddy.modules.highwaynav.xaero.MapLine;
import com.hunterbuddy.modules.highwaynav.xaero.TempWaypoint;
import com.hunterbuddy.modules.highwaynav.xaero.XaeroMapLines;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class MapRoutePath {
    private final XaeroMapLines lines = new XaeroMapLines();
    private int drawnCount = -1;

    void refresh(List<TempWaypoint> waypoints, double playerX, double playerZ) {
        if (waypoints.size() == drawnCount) return;
        drawnCount = waypoints.size();
        List<MapLine> all = new ArrayList<>();
        double fromX = playerX;
        double fromZ = playerZ;
        for (TempWaypoint waypoint : waypoints.stream().sorted(Comparator.comparingLong(TempWaypoint::createdAt)).toList()) {
            Plan plan = HighwayRouter.compute(fromX, fromZ, waypoint.x(), waypoint.z());
            if (plan.route() != null) all.addAll(segments(plan.route()));
            fromX = waypoint.x();
            fromZ = waypoint.z();
        }
        lines.draw(all);
    }

    void clear() {
        drawnCount = -1;
        lines.clear();
    }

    private static List<MapLine> segments(Route route) {
        List<MapLine> segments = new ArrayList<>();
        List<Vec2d> points = route.waypoints();
        for (int i = 0; i + 1 < points.size(); i++) {
            segments.add(new MapLine((int) points.get(i).x(), (int) points.get(i).z(), (int) points.get(i + 1).x(), (int) points.get(i + 1).z()));
        }
        return segments;
    }
}
