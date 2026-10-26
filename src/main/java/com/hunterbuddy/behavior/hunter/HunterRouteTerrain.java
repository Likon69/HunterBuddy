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
        return !route.navigation.knowledge(route.runtime.regions().grid(), route.dimension(), HunterCell.key(cellX, cellZ)).open();
    }

    @Override
    public HunterPathResult<List<HunterGroundPoint>> pathTo(HunterGroundPoint from, HunterGroundPoint goal) {
        long target = HunterCell.key((int) Math.floor(goal.x() / CELL_BLOCKS), (int) Math.floor(goal.z() / CELL_BLOCKS));
        HunterPathQuery query = new HunterPathQuery(route.runtime.regions().grid(), route.dimension(),
            new HunterGroundPoint(from.x() / CELL_BLOCKS, from.z() / CELL_BLOCKS), target);
        return route.paths.cellsAhead(query).map(cells -> cells.stream().map(HunterRouteTerrain::center).toList());
    }

    @Override
    public boolean highway(int cellX, int cellZ) {
        double corridor = route.era() == ChunkEra.MODERN_STORED ? route.settings.integer("modern-highway-corridor") : route.tuning().highwayTolerance();
        return route.highways.distance(route.dimension(), HunterCell.key(cellX, cellZ)) <= corridor;
    }

    private static HunterGroundPoint center(long cell) {
        return new HunterGroundPoint(HunterCell.x(cell) * CELL_BLOCKS + CELL_CENTER, HunterCell.z(cell) * CELL_BLOCKS + CELL_CENTER);
    }
}
