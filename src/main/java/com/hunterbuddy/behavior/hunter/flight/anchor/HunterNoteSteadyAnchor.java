package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.flight.following.HunterGlideClock;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteSteadyAnchor extends Action {
    private final HunterRoute route;
    private final String stage;
    private final HunterGlideClock clock;

    public HunterNoteSteadyAnchor(HunterRoute route, String stage, HunterGlideClock clock) {
        super("note-steady-anchor");
        this.route = route;
        this.stage = stage;
        this.clock = clock;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.runtime().log("STEADY_ANCHOR stage=" + stage + " ticks=" + clock.ticks());
        return Success.INSTANCE;
    }
}
