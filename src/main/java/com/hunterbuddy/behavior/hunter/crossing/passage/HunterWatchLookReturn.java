package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;

public final class HunterWatchLookReturn extends Action {
    private final HunterRoute route;

    public HunterWatchLookReturn(HunterRoute route) {
        super("watch-look-return");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterCrossingHold hold = route.crossingRun().crossingHold();
        boolean late = hold.lookReady() && !hold.lookBlockedNoted() && !route.crossingRun().skipSelected()
            && route.runState().clockTick() - hold.lookReadyTick() > HunterTreeKit.stageTicks(route);
        if (late) {
            hold.noteLookBlocked();
            route.runtime().log("LOOK_RETURN_BLOCKED reason=no-return-chosen guidedFlight=" + route.pilot().guidedFlight() + " endMode=" + route.pilot().endMode()
                + " selectionActive=" + route.selection().active());
        }
        return new Running("watching the return of a look");
    }
}
