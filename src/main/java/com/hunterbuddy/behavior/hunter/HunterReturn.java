package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterReturn extends Node {
    private final HunterRoute route;

    public HunterReturn(HunterRoute route) { super("hunter-return-through-flight-stack"); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        route.runtime.log("RETURN_REQUESTED reason=" + route.result);
        return Success.INSTANCE;
    }
}
