package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.spatial.HunterDegrees;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;

public final class HunterOrderedBranchEntry {
    private HunterOrderedBranchEntry() {}

    private static final int MAX_CHUNKS = 3;

    public static boolean available(HunterRoute route, long cell) {
        HunterTrailMap map = route.runtime().regions().grid() == null ? null : route.runtime().regions().grid().trailMap();
        if (map == null) return false;
        HunterTrailMap.Branch branch = resolve(map, null, cell);
        return branch != null && !branch.line().isEmpty();
    }

    public static String enter(HunterRoute route, String given, long cell, double heading) {
        HunterTrailMap map = route.runtime().regions().grid().trailMap();
        HunterTrailMap.Branch branch = resolve(map, given, cell);
        if (branch == null || branch.line().isEmpty()) {
            return none(route, given, heading, "no loaded branch within " + MAX_CHUNKS + " chunks of the click");
        }
        String branchId = branch.id();
        List<Long> line = branch.line();
        int at = HunterSelectionPlan.nearest(line, cell);
        int prev = Math.max(at - 1, 0);
        int next = Math.min(at + 1, line.size() - 1);
        double along = HunterSelectionPlan.tangent(line, at);
        boolean forward = prev == next || Math.cos(along - heading) >= 0;
        double sense = forward ? along : along + Math.PI;
        long end = forward ? line.getLast() : line.getFirst();
        route.acquisition().beginMission(sense, "branch-entry");
        route.branchControl().resumeBand(line.get(at), sense);
        route.runtime().regions().grid().trailMap().resume(branchId, line.get(at), sense);
        route.runtime().regions().grid().trailMap().orient(branchId, end);
        route.pilot().enterSelectedBranch(branchId);
        route.movement().reset();
        route.runtime().log("ORDER_BRANCH_ENTERED branch=" + branchId + " given=" + given + " forward=" + forward + " heading=" + HunterDegrees.of(heading) + " mission=" + HunterDegrees.of(sense));
        return branchId;
    }

    private static String none(HunterRoute route, String given, double heading, String reason) {
        route.runtime().log("ORDER_BRANCH_NONE given=" + given + " reason=" + reason);
        route.branchControl().beginArrivalAcquisition(heading);
        route.runtime().log("ORDER_ARRIVAL_ACQUISITION heading=" + Math.round(Math.toDegrees(heading)));
        return null;
    }

    private static HunterTrailMap.Branch resolve(HunterTrailMap map, String given, long cell) {
        HunterTrailMap.Branch known = map.branch(given);
        if (known != null) return known;
        known = map.branch(map.owner(cell));
        if (known != null) return known;
        HunterTrailMap.Branch best = null;
        long bestDistance = MAX_CHUNKS * MAX_CHUNKS + 1;
        for (HunterTrailMap.Branch candidate : map.around(HunterCell.x(cell), HunterCell.z(cell), MAX_CHUNKS)) {
            for (long lineCell : candidate.line()) {
                long dx = HunterCell.x(lineCell) - HunterCell.x(cell);
                long dz = HunterCell.z(lineCell) - HunterCell.z(cell);
                long distance = dx * dx + dz * dz;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = candidate;
                }
            }
        }
        return best;
    }
}
