package com.hunterbuddy.behavior.hunter.route.lead;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.Comparator;

public final class HunterTrailResume {
    private static final int REACH_CHUNKS = 1;
    private static final int BOX_CHUNKS = 2;
    private static final double BLOCKS_PER_CHUNK = 16.0;

    private HunterTrailResume() {}

    public static long nearestCell(HunterRoute route, HunterSegment saved) {
        return saved.centerline().stream().min(Comparator.comparingDouble(route.navigation()::distance)).orElseThrow();
    }

    public static boolean regionReady(HunterRoute route, long cell) {
        return route.runtime().regions().grid() != null
            && route.runtime().regions().regionReady(route.session().dimension(), HunterCell.x(cell) * BLOCKS_PER_CHUNK + BLOCKS_PER_CHUNK / 2, HunterCell.z(cell) * BLOCKS_PER_CHUNK + BLOCKS_PER_CHUNK / 2);
    }

    public static HunterSegment find(HunterRoute route, HunterSegment saved, long cell, double heading) {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null) return null;
        HunterSegment found = route.navigation().nearest(grid, route.session().dimension(), HunterCell.x(cell), HunterCell.z(cell), heading, route.navigation().tuning(),
            saved.era(), false, REACH_CHUNKS, BOX_CHUNKS);
        return found != null && found.centerline().contains(cell) ? found : null;
    }
}
