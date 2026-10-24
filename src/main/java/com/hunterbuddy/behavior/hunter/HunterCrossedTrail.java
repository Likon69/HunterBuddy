package com.hunterbuddy.behavior.hunter;

final class HunterCrossedTrail {
    private HunterCrossedTrail() {}

    static Long nearest(HunterRoute route, HunterGrid grid) {
        int radius = route.vd();
        double corridor = route.settings.integer("modern-highway-corridor");
        int visited = route.settings.integer("modern-visited-chunks");
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > radius || distance >= best) continue;
            long cell = HunterCell.key(route.x() + dx, route.z() + dz);
            if (!route.navigation.era(grid, route.dimension(), HunterCell.x(cell), HunterCell.z(cell)).trail()) continue;
            if (route.highways.distance(route.dimension(), cell) <= corridor || HunterExploration.visitedWithin(grid, cell, visited)) continue;
            nearest = cell;
            best = distance;
        }
        return nearest;
    }
}
