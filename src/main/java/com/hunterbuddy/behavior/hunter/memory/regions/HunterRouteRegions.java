package com.hunterbuddy.behavior.hunter.memory.regions;
import java.util.function.LongPredicate;

import com.hunterbuddy.behavior.hunter.memory.session.HunterPilotState;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public interface HunterRouteRegions {
    HunterGrid grid();
    HunterGrid grid(HunterDimension dim);
    default CompletableFuture<HunterSelectionRegions.Data> selectionTrail(Set<Long> regionKeys, Set<String> ids, HunterDimension dimension) { return noSelectionTrail(); }

    private static CompletableFuture<HunterSelectionRegions.Data> noSelectionTrail() {
        return CompletableFuture.completedFuture(new HunterSelectionRegions.Data(Map.of(), List.of(), cell -> false));
    }

    default CompletableFuture<Map<String, HunterTrailMap.Branch>> selectionBranches(List<String> ids) { return residentBranches(grid(), ids); }

    default CompletableFuture<Map<String, HunterTrailMap.Branch>> selectionBranches(List<String> ids, HunterDimension dimension) { return residentBranches(grid(dimension), ids); }

    private static CompletableFuture<Map<String, HunterTrailMap.Branch>> residentBranches(HunterGrid grid, List<String> ids) {
        Map<String, HunterTrailMap.Branch> found = new HashMap<>();
        if (grid != null) for (String id : ids) {
            HunterTrailMap.Branch branch = grid.trailMap().branch(id);
            if (branch != null) found.put(id, branch);
        }
        return CompletableFuture.completedFuture(Map.copyOf(found));
    }
    HunterMemory memory();
    CompletableFuture<Void> savePilotState(HunterPilotState snapshot);
    CompletableFuture<Void> savePilotState(String server, HunterPilotState snapshot);
    CompletableFuture<Void> save(HunterDimension dimension, long key);
    boolean regionReady(HunterDimension dim, double x, double z);
    default boolean regionReadyPinned(HunterDimension dim, double x, double z) { return regionReady(dim, x, z); }
    default void unpinRegions() {}
    boolean loadAt(int x, int z);
    CompletableFuture<HunterFrontier> savedFrontier(double x, double z, Set<String> excluded, LongPredicate allowed);
    default CompletableFuture<HunterGridBits> loadBits(HunterDimension dimension) { return CompletableFuture.completedFuture(HunterGridBits.EMPTY); }
    void complete(HunterSegment segment);
}
