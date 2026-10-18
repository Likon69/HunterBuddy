package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterMissionAttempt extends Decorator {
    private final HunterRoute route;

    public HunterMissionAttempt(HunterRoute route, Node child) { super("hunter-record-flight-failure", child); this.route = route; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) {
            route.result = "mission failed [" + failure.code() + "]: " + failure.reason();
            route.runtime.log("MISSION_FAILED reason=" + route.result);
            route.outputs.flight().releasePilot(ctx.owner());
        }
        return result;
    }
}
