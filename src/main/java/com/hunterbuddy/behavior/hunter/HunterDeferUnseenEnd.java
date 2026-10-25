package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterDeferUnseenEnd extends Action {
    private final HunterRoute route;

    public HunterDeferUnseenEnd(HunterRoute route) { super("defer-unseen-end"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.deferUnseenEnd(ctx);
        return Success.INSTANCE;
    }
}
