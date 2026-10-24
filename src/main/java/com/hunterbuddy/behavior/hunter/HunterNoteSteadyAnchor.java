package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteSteadyAnchor extends Action {
    private final HunterRoute route;
    private final String stage;
    private final HunterGlideClock clock;

    HunterNoteSteadyAnchor(HunterRoute route, String stage, HunterGlideClock clock) {
        super("note-steady-anchor");
        this.route = route;
        this.stage = stage;
        this.clock = clock;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.runtime.log("STEADY_ANCHOR stage=" + stage + " ticks=" + clock.ticks());
        return Success.INSTANCE;
    }
}
