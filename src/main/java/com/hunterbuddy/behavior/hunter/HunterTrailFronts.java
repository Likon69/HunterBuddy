package com.hunterbuddy.behavior.hunter;

import java.util.HashMap;
import java.util.Map;

final class HunterTrailFronts {
    private final HunterTrailChunks chunks;
    private final Map<Long, Boolean> trails = new HashMap<>();
    private final Map<Long, Boolean> known = new HashMap<>();
    private long revision = -1;
    private long player;
    private int radius;
    private long flushes;
    private boolean held;

    HunterTrailFronts(HunterTrailChunks chunks) { this.chunks = chunks; }

    static int radius(HunterGrid grid, int viewDistance) { return grid.measuredVd > 0 ? grid.measuredVd : viewDistance; }

    boolean held() { return held; }

    long flushes() { return flushes; }

    void refresh(HunterGrid grid, long cell, int pending) {
        held = chunks.mapOpen();
        if (held) return;
        if (grid.perceptionRevision() != revision) {
            trails.clear();
            known.clear();
            flushes++;
            revision = grid.perceptionRevision();
        }
        if (cell != player || pending != radius) {
            known.clear();
            flushes++;
            player = cell;
            radius = pending;
        }
    }

    boolean trail(HunterGrid grid, HunterDimension dimension, long cell) {
        return trails.computeIfAbsent(cell, key -> chunks.era(grid, dimension, HunterCell.x(key), HunterCell.z(key)).trail());
    }

    boolean front(HunterGrid grid, HunterDimension dimension, long cell) {
        return known.computeIfAbsent(cell, key -> trail(grid, dimension, key) && touchesNeverLoaded(grid, dimension, key));
    }

    boolean inside(long center, long cell) {
        int regions = chunks.reliableRegions();
        return near(HunterCell.x(center), HunterCell.x(cell), regions) && near(HunterCell.z(center), HunterCell.z(cell), regions);
    }

    private static boolean near(int from, int to, int regions) {
        return Math.abs(Math.floorDiv(from, HunterRegion.CHUNKS) - Math.floorDiv(to, HunterRegion.CHUNKS)) <= regions;
    }

    private boolean touchesNeverLoaded(HunterGrid grid, HunterDimension dimension, long cell) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if ((dx != 0 || dz != 0) && chunks.neverLoaded(grid, dimension, HunterCell.x(cell) + dx, HunterCell.z(cell) + dz)) return true;
        }
        return false;
    }
}
