package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Branch;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Junction;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap.Saved;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class HunterTrailSnapshot {
    private static final int REGION_CHUNKS = 32;

    private final HunterTrailGraph geometry;
    private final HunterTrailCursor cursorState;
    private final HunterTrailFrontiers frontiers;

    HunterTrailSnapshot(HunterTrailGraph geometry, HunterTrailCursor cursorState, HunterTrailFrontiers frontiers) {
        this.geometry = geometry;
        this.cursorState = cursorState;
        this.frontiers = frontiers;
    }

    Saved snapshot(long region) {
        List<Branch> local = geometry.index().window(HunterCell.x(region) * REGION_CHUNKS, HunterCell.z(region) * REGION_CHUNKS, REGION_CHUNKS).stream()
            .map(geometry.branchTable()::get).filter(branch -> branch != null && branch.owner() == region).toList();
        Map<String, Set<String>> intervals = new HashMap<>();
        Map<String, Double> positions = new HashMap<>();
        Map<String, Integer> orientation = new HashMap<>();
        for (Branch branch : local) {
            intervals.put(branch.id(), Set.copyOf(cursorState.coverage(branch.id())));
            positions.put(branch.id(), cursorState.positionValue(branch.id()));
            orientation.put(branch.id(), cursorState.directionValue(branch.id()));
        }
        Map<String, Long> queue = frontiers.queueOf(region);
        List<Junction> localJunctions = geometry.junctionsAt(region).stream().map(geometry.junctionTable()::get).toList();
        return new Saved(local, Map.copyOf(intervals), Map.copyOf(positions), Map.copyOf(orientation), Map.copyOf(queue), localJunctions,
            geometry.trace().snapshot(region), geometry.bits().of(local.stream().map(Branch::id).collect(java.util.stream.Collectors.toSet())));
    }

    void install(Saved saved, long region) {
        geometry.installRegion(region);
        if (saved == null) return;
        for (Branch branch : saved.branches()) if (branch.owner() == region && !geometry.branchTable().containsKey(branch.id())) {
            List<Long> line = geometry.availableRun(branch.line(), cell -> true, branch.line().getFirst());
            if (line.size() >= 2) geometry.putBranch(new Branch(branch.id(), branch.parent(), line, branch.width()));
        }
        saved.covered().forEach((id, intervals) -> { if (geometry.branchTable().containsKey(id)) cursorState.restoreCoverage(id, intervals); });
        saved.cursors().forEach((id, cursor) -> {
            Branch branch = geometry.branchTable().get(id);
            if (branch != null) cursorState.restorePosition(id, Math.clamp(cursor, 0, branch.line().size() - 1));
        });
        saved.directions().forEach((id, direction) -> { if (geometry.branchTable().containsKey(id)) cursorState.restoreDirection(id, direction); });
        frontiers.restoreQueue(saved.frontierOrder(), region);
        if (saved.junctions() != null) saved.junctions().forEach(geometry::putJunction);
        if (saved.bits() != null) saved.bits().forEach(bit -> { if (bit.path().size() >= 2 && geometry.branchTable().containsKey(bit.branch())) geometry.bits().put(bit); });
        geometry.trace().install(saved.traces(), region);
    }

    void evict(long region) {
        Set<String> local = geometry.index().window(HunterCell.x(region) * REGION_CHUNKS, HunterCell.z(region) * REGION_CHUNKS, REGION_CHUNKS);
        for (String id : local) {
            Branch branch = geometry.branchTable().get(id);
            if (branch != null && branch.owner() == region && !id.equals(cursorState.engaged())) { geometry.removeGeometry(id); geometry.forgetBranch(id); }
        }
        for (String id : Set.copyOf(geometry.junctionsAt(region))) geometry.removeJunction(id);
        frontiers.forgetRegion(region);
        geometry.finishEviction(region);
    }
}
