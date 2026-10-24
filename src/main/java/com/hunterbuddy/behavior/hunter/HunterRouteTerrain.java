package com.hunterbuddy.behavior.hunter;

import java.util.List;

final class HunterRouteTerrain implements HunterTrailCarrot.Terrain {
    private static final int CELL_BLOCKS = 16;
    private static final int CELL_CENTER = 8;
    private final HunterRoute route;

    HunterRouteTerrain(HunterRoute route) { this.route = route; }

    @Override
    public boolean allowed(int cellX, int cellZ) {
        HunterGrid grid = route.runtime.regions().grid();
        if (!route.trailAllowed(grid, cellX, cellZ)) return false;
        route.navigation.noteZoneUse(grid, route.dimension(), cellX, cellZ);
        return true;
    }

    @Override
    public boolean seen(int cellX, int cellZ) {
        return route.navigation.era(route.runtime.regions().grid(), route.dimension(), cellX, cellZ) != ChunkEra.UNSEEN;
    }

    @Override
    public List<HunterGroundPoint> pathTo(HunterGroundPoint from, HunterGroundPoint goal) {
        long target = HunterCell.key((int) Math.floor(goal.x() / CELL_BLOCKS), (int) Math.floor(goal.z() / CELL_BLOCKS));
        return route.paths.cellsAhead(route.runtime.regions().grid(), route.dimension(), from.x() / CELL_BLOCKS, from.z() / CELL_BLOCKS, target)
            .stream().map(HunterRouteTerrain::center).toList();
    }

    private static HunterGroundPoint center(long cell) {
        return new HunterGroundPoint(HunterCell.x(cell) * CELL_BLOCKS + CELL_CENTER, HunterCell.z(cell) * CELL_BLOCKS + CELL_CENTER);
    }
}
