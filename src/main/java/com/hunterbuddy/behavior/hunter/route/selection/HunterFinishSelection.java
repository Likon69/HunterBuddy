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
        Double mission = route.acquisition().missionHeading();
        route.branchControl().acquireNearestAfterEnd(mission != null ? mission : route.branch().heading(), true);
        return Success.INSTANCE;
    }
}
