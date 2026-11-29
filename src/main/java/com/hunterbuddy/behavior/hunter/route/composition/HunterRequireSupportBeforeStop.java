package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.orders.HunterRequireLandedDry;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeOutcome;

public final class HunterRequireSupportBeforeStop extends Action {
    private final HunterRoute route;

    public HunterRequireSupportBeforeStop(HunterRoute route) {
        super("require-support-before-stop");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        String missing = HunterRequireLandedDry.notLanded(route, ctx.sensors());
        if (missing == null) return Success.INSTANCE;
        route.runState().withdrawResumeEnd();
        HunterResumeOutcome.resumeLanding();
        route.runtime().log("RESUME_STOP_CANCELLED reason=" + missing);
        return new Running("support lost before the stop: back to landing");
    }
}
