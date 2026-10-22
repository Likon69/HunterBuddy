package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterProbeEnd extends Action {
    private final HunterRoute route;

    public HunterProbeEnd(HunterRoute route) {
        super("probe-modern-trail-end");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.modernTrail.endProbeStarted()) route.runtime.log("PROBE_END start");
            route.modernTrail.noteEndProbe(ctx);
            route.heading = route.modernTrail.steadyHeading();
            route.aimProbe(ctx);
            return new Running("probing straight ahead before recording a modern trail end");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
