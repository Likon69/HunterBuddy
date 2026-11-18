package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterFinishSelection extends Action {
    private final HunterRoute route;

    HunterFinishSelection(HunterRoute route) { super("finish-selection"); this.route = route; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.selection.complete();
        route.beginArrivalAcquisition(route.heading);
        return Success.INSTANCE;
    }
}
