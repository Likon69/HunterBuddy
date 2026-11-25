package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.ArrayList;
import java.util.List;

final class HunterOrderArrivalLog {
    private final HunterPilotPosition position;
    private final HunterBranchRun branch;
    private final HunterPlayerView player;
    private final HunterExitRegistry exits;
    private final HunterPilotOrders orders;

    String frontAngles(HunterFrontPath.Found result, long here) {
        double tangent = position.grid().trailMap().tangent();
        double base = Double.isFinite(tangent) ? tangent : branch.acquisitionHeading();
        int radius = HunterTrailFronts.radius(position.grid(), player.viewDistance());
        List<Long> fronts = new ArrayList<>(List.of(result.path().getLast()));
        result.others().stream().map(HunterFrontPath.Other::cell).filter(cell -> HunterFrontPath.cellsApart(cell, here) <= radius).forEach(fronts::add);
        return fronts.stream().map(cell -> Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(Math.atan2(HunterCell.z(cell) - HunterCell.z(here),
            HunterCell.x(cell) - HunterCell.x(here)) - base, 2 * Math.PI))))
            + (orders.departedFront() != null && exits.byId(orders.departedFront()).filter(exit -> exit.overlaps(List.of(cell))).isPresent() ? "L" : "")).toList().toString();
    }

    String branchAngle(HunterFrontPath.Found result, long here) {
        double tangent = position.grid().trailMap().tangent();
        if (result.path().isEmpty() || !Double.isFinite(tangent)) return "na";
        long goal = result.path().getLast();
        double heading = Math.atan2(HunterCell.z(goal) - HunterCell.z(here), HunterCell.x(goal) - HunterCell.x(here));
        return String.valueOf(Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(heading - tangent, 2 * Math.PI)))));
    }

    HunterOrderArrivalLog(HunterPilotPosition position, HunterBranchRun branch, HunterPlayerView player, HunterExitRegistry exits, HunterPilotOrders orders) {
        this.position = position;
        this.branch = branch;
        this.player = player;
        this.exits = exits;
        this.orders = orders;
    }
}
