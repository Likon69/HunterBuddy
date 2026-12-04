package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

final class HunterTrailPastTheEnd {
    private static final double CONE_COSINE = 0.5;

    private HunterTrailPastTheEnd() {}

    static Long find(HunterRoute route, HunterGrid grid, double heading) {
        int radius = route.navigation().vd();
        int x = route.navigation().x(), z = route.navigation().z();
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance == 0 || distance > radius || distance >= best) continue;
            if ((dx * Math.cos(heading) + dz * Math.sin(heading)) / distance < CONE_COSINE) continue;
            long cell = HunterCell.key(x + dx, z + dz);
            if (!route.navigation().trailCell(cell) || grid.trailMap().followed(cell, grid.trailMap().width())) continue;
            nearest = cell;
            best = distance;
        }
        return nearest;
    }
}
