package com.hunterbuddy.behavior.hunter.route.orders;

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
            route.runtime().log("ORDER_BRANCH_NONE given=" + given + " reason=no loaded branch within " + MAX_CHUNKS + " chunks of the click");
            route.branchControl().beginArrivalAcquisition(heading);
            route.runtime().log("ORDER_ARRIVAL_ACQUISITION heading=" + Math.round(Math.toDegrees(heading)));
            return null;
        }
        String branchId = branch.id();
        List<Long> line = branch.line();
        int at = HunterSelectionPlan.nearest(line, cell);
        int prev = Math.max(at - 1, 0);
        int next = Math.min(at + 1, line.size() - 1);
        double along = Math.atan2(HunterCell.z(line.get(next)) - HunterCell.z(line.get(prev)), HunterCell.x(line.get(next)) - HunterCell.x(line.get(prev)));
        boolean forward = prev == next || Math.cos(along - heading) >= 0;
        HunterMapOrders.place(route.runtime().world().server(), new HunterMapOrders.Order(HunterMapOrders.Kind.FOLLOW_SELECTION, List.of(branchId),
            route.session().dimension(), line.get(at), forward ? along : along + Math.PI));
        route.runtime().log("ORDER_BRANCH_ENTERED branch=" + branchId + " given=" + given + " forward=" + forward + " heading=" + Math.round(Math.toDegrees(heading)));
        return branchId;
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
