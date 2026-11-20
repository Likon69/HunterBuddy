package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTipReader;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import java.util.HashMap;
import java.util.Map;

final class HunterBranchObservations {
    private static final long TRAIL_COUNT_TICKS = 40;
    private static final int TRAIL_COUNT_ENTRIES = 256;
    private static final long OBSERVATION_HASH_FACTOR = 31;
    private static final int MAX_END_OBSERVATION_REACH = 64;
    private final HunterRoute route;
    private final Map<Long, long[]> trailCellCounts = new HashMap<>();
    private final Map<String, EndObservation> endObservations = new HashMap<>();

    HunterBranchObservations(HunterRoute route) { this.route = route; }
    void clearEnds() { endObservations.clear(); }

    Long endObservation(HunterFrontier frontier) {
        EndObservation known = endObservations.get(frontier.id());
        if (known != null && route.runState().clockTick() - known.tick() < TRAIL_COUNT_TICKS) return known.signature();
        HunterGrid grid = route.runtime().regions().grid();
        HunterTrailMap.Branch branch = grid == null ? null : grid.trailMap().branch(frontier.segment());
        if (branch == null) return null;
        int reach = Math.min(MAX_END_OBSERVATION_REACH, HunterTipReader.lobeReach(branch.width()) + 1);
        long signature = reach;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.hypot(dx, dz) > reach) continue;
            int x = HunterCell.x(frontier.target()) + dx, z = HunterCell.z(frontier.target()) + dz;
            if (!grid.regions().containsKey(HunterRegion.key(x, z))) return null;
            ChunkEra era = route.navigation().era(grid, route.session().dimension(), x, z);
            signature = OBSERVATION_HASH_FACTOR * signature + era.ordinal();
        }
        if (endObservations.size() >= TRAIL_COUNT_ENTRIES) endObservations.clear();
        endObservations.put(frontier.id(), new EndObservation(route.runState().clockTick(), signature));
        return signature;
    }

    int countTrail(long center) {
        HunterGrid grid = route.runtime().regions().grid();
        int radius = route.navigation().vd();
        int count = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (route.navigation().era(grid, route.session().dimension(), HunterCell.x(center) + dx, HunterCell.z(center) + dz).trail()) count++;
        }
        return count;
    }

    int trailCellsNear(long center) {
        long[] known = trailCellCounts.get(center);
        if (known != null && route.runState().clockTick() - known[0] < TRAIL_COUNT_TICKS) return (int) known[1];
        if (trailCellCounts.size() > TRAIL_COUNT_ENTRIES) trailCellCounts.clear();
        int count = countTrail(center);
        trailCellCounts.put(center, new long[]{route.runState().clockTick(), count});
        return count;
    }

    private record EndObservation(long tick, long signature) {}
}
