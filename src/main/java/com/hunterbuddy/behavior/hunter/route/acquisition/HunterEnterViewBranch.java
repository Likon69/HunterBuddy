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
        String id = HunterOrderedBranchEntry.enter(route, null, cell, heading);
        if (id != null) route.selection().markViewBranch(id);
        return Success.INSTANCE;
    }
}
