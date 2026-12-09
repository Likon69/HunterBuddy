package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderedBranchEntry;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

public final class HunterEnterViewBranch extends Action {
    private final HunterRoute route;

    public HunterEnterViewBranch(HunterRoute route) { super("enter-view-branch"); this.route = route; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        double heading = route.acquisition().viewHeading();
        route.acquisition().clearViewStart();
        long cell = HunterCell.key(route.navigation().x(), route.navigation().z());
        String branch = HunterOrderedBranchEntry.enter(route, null, cell, heading);
        if (branch != null && !frontAhead(ctx)) {
            route.runtime().log("VIEW_BRANCH_NO_FRONT branch=" + branch + " heading=" + Math.round(Math.toDegrees(heading)) + " action=nearest-frontier");
            route.branchControl().beginArrivalAcquisition(heading);
            route.acquisition().noteViewEntry();
        }
        return Success.INSTANCE;
    }

    private boolean frontAhead(TickContext ctx) {
        return ctx.sensors().gliding() || route.pilot().path(ctx.sensors()) != null || route.pilot().admittedFront() || route.pilot().endMode();
    }
}
