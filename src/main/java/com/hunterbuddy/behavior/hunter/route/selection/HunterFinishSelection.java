package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterFinishSelection extends Action {
    private final HunterRoute route;

    HunterFinishSelection(HunterRoute route) { super("finish-selection"); this.route = route; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.selection().complete();
        route.acquisition().beginArrivalAcquisition(route.branch().heading());
        return Success.INSTANCE;
    }
}
