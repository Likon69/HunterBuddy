package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

public final class HunterCrossedTrail {
    private HunterCrossedTrail() {}

    public static Long nearest(HunterRoute route, HunterGrid grid) {
        int radius = route.navigation().vd();
        double corridor = route.settings().integer("modern-highway-corridor");
        int visited = route.settings().integer("modern-visited-chunks");
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > radius || distance >= best) continue;
            long cell = HunterCell.key(route.navigation().x() + dx, route.navigation().z() + dz);
            if (!route.navigation().era(grid, route.session().dimension(), HunterCell.x(cell), HunterCell.z(cell)).trail()) continue;
            if (route.navigation().highways().distance(route.session().dimension(), cell) <= corridor || HunterExploration.visitedWithin(grid, cell, visited)) continue;
            nearest = cell;
            best = distance;
        }
        return nearest;
    }
}
