package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterFinishSelection extends Action {
    private final HunterRoute route;

    HunterFinishSelection(HunterRoute route) { super("finish-selection"); this.route = route; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.selection().complete();
        route.branchControl().beginArrivalAcquisition(route.branch().heading());
        route.acquisition().noteSelectionEnd();
        return Success.INSTANCE;
    }
}
