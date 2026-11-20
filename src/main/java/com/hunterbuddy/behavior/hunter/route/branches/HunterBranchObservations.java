package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTipReader;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import java.util.HashMap;
import java.util.Map;

final class HunterBranchObservations {
    private final HunterRunState runState;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRouteRuntime runtime;

    private static final long TRAIL_COUNT_TICKS = 40;
    private static final int TRAIL_COUNT_ENTRIES = 256;
    private static final long OBSERVATION_HASH_FACTOR = 31;
    private static final int MAX_END_OBSERVATION_REACH = 64;
    private final Map<Long, long[]> trailCellCounts = new HashMap<>();
    private final Map<String, EndObservation> endObservations = new HashMap<>();

    void clearEnds() { endObservations.clear(); }

    Long endObservation(HunterFrontier frontier) {
        EndObservation known = endObservations.get(frontier.id());
        if (known != null && this.runState.clockTick() - known.tick() < TRAIL_COUNT_TICKS) return known.signature();
        HunterGrid grid = this.runtime.regions().grid();
        HunterTrailMap.Branch branch = grid == null ? null : grid.trailMap().branch(frontier.segment());
        if (branch == null) return null;
        int reach = Math.min(MAX_END_OBSERVATION_REACH, HunterTipReader.lobeReach(branch.width()) + 1);
        long signature = reach;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.hypot(dx, dz) > reach) continue;
            int x = HunterCell.x(frontier.target()) + dx, z = HunterCell.z(frontier.target()) + dz;
            if (!grid.regions().containsKey(HunterRegion.key(x, z))) return null;
            ChunkEra era = this.navigation.era(grid, this.session.dimension(), x, z);
            signature = OBSERVATION_HASH_FACTOR * signature + era.ordinal();
        }
        if (endObservations.size() >= TRAIL_COUNT_ENTRIES) endObservations.clear();
        endObservations.put(frontier.id(), new EndObservation(this.runState.clockTick(), signature));
        return signature;
    }

    int countTrail(long center) {
        HunterGrid grid = this.runtime.regions().grid();
        int radius = this.navigation.vd();
        int count = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (this.navigation.era(grid, this.session.dimension(), HunterCell.x(center) + dx, HunterCell.z(center) + dz).trail()) count++;
        }
        return count;
    }

    int trailCellsNear(long center) {
        long[] known = trailCellCounts.get(center);
        if (known != null && this.runState.clockTick() - known[0] < TRAIL_COUNT_TICKS) return (int) known[1];
        if (trailCellCounts.size() > TRAIL_COUNT_ENTRIES) trailCellCounts.clear();
        int count = countTrail(center);
        trailCellCounts.put(center, new long[]{this.runState.clockTick(), count});
        return count;
    }

    private record EndObservation(long tick, long signature) {}

    HunterBranchObservations(HunterRunState runState, HunterNavigation navigation, HunterRouteSession session, HunterRouteRuntime runtime) {
        this.runState = runState;
        this.navigation = navigation;
        this.session = session;
        this.runtime = runtime;
    }

}
