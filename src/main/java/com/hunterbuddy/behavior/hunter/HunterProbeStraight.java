package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterProbeStraight extends Action {
    private final HunterRoute route;

    public HunterProbeStraight(HunterRoute route) {
        super("probe-modern-trail-straight");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.modernTrail.straightStarted()) route.runtime.log("PROBE_STRAIGHT start");
            route.modernTrail.noteStraightProbe(ctx);
            route.heading = route.modernTrail.steadyHeading();
            route.aimProbe(ctx);
            return new Running("probing straight ahead for a modern trail continuation");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
