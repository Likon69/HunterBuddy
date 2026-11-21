package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;

final class HunterOrderedBranchEntry {
    private HunterOrderedBranchEntry() {}

    static void enter(HunterRoute route, String branchId, long cell) {
        HunterTrailMap map = route.runtime().regions().grid().trailMap();
        HunterTrailMap.Branch branch = map.branch(branchId);
        if (branch == null || branch.line().isEmpty()) return;
        List<Long> line = branch.line();
        int at = nearest(line, cell);
        long from = HunterCell.key((int) Math.floor(route.player().x()) >> 4, (int) Math.floor(route.player().z()) >> 4);
        double travel = Math.atan2(HunterCell.z(cell) - HunterCell.z(from), HunterCell.x(cell) - HunterCell.x(from));
        int prev = Math.max(at - 1, 0);
        int next = Math.min(at + 1, line.size() - 1);
        double along = Math.atan2(HunterCell.z(line.get(next)) - HunterCell.z(line.get(prev)), HunterCell.x(line.get(next)) - HunterCell.x(line.get(prev)));
        boolean forward = prev == next || from == cell || Math.cos(along - travel) >= 0;
        double heading;
        long end;
        if (prev == next) {
            heading = travel;
            end = line.getLast();
        } else {
            heading = forward ? along : along + Math.PI;
            end = forward ? line.getLast() : line.getFirst();
        }
        route.branchControl().resumeBand(line.get(at), heading);
        map.resume(branchId, line.get(at), heading);
        map.orient(branchId, end);
        route.pilot().enterSelectedBranch(branchId);
        route.movement().reset();
        route.runtime().log("ORDER_BRANCH_ENTERED branch=" + branchId + " forward=" + forward + " heading=" + Math.round(Math.toDegrees(heading)));
    }

    private static int nearest(List<Long> line, long cell) {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < line.size(); i++) {
            long dx = HunterCell.x(line.get(i)) - HunterCell.x(cell);
            long dz = HunterCell.z(line.get(i)) - HunterCell.z(cell);
            long distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }
}
