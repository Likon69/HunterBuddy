package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.Objects;

public final class HunterBeginLead extends Action {
    private final HunterRoute route;

    public HunterBeginLead(HunterRoute route) {
        super("begin-lead");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterLineDetour detour = route.lineRun().detour();
        HunterLineDetour.Request request = detour.takeRequest();
        if (request == null) return Success.INSTANCE;
        detour.suspend(request, route.runState().clockTick());
        try {
            follow(request);
            route.acquisition().markAcquired();
            route.runtime().log("LEAD_FOLLOW_BEGIN id=" + request.portal() + " target=" + request.target().kind());
            return Success.INSTANCE;
        } catch (RuntimeException ex) {
            detour.resume("begin-failed");
            return fail(FailureCode.REFUSED, Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }

    private void follow(HunterLineDetour.Request request) {
        HunterLeadTarget target = request.target();
        if (target.kind() == HunterLeadTarget.Kind.MODERN) route.branchControl().selectBand(target.cell(), request.heading(), route.pilot());
        else route.branchControl().select(target.segment(), request.heading());
    }
}
