package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteLavaCaughtCut extends Action {
    private final HunterRoute route;

    public HunterNoteLavaCaughtCut(HunterRoute route) { super("note-lava-caught-crossing-cut"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterCheckContext check = route.crossingRun().skip();
        if (check == null || check.drop().cut() == null) return Success.INSTANCE;
        check.aim().noteAirPassFailed();
        check.drop().clear();
        route.runtime().log("CROSSING_CUT_CAUGHT_BY_LAVA check=" + check.id());
        return Success.INSTANCE;
    }
}
