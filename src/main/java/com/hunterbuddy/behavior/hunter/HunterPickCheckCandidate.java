package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterPickCheckCandidate extends Action {
    private final HunterRoute route;

    public HunterPickCheckCandidate(HunterRoute route) {
        super("pick-check-candidate");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.end == null && route.check == null && route.skip == null && !route.crossingRefused && ctx.tick() - route.consideredAt >= 20) {
                route.consideredAt = ctx.tick();
                route.check = route.candidates.pick();
            }
            return new Running("watching portal check candidates");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
