package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;

public final class HunterReportRoute extends Action {
    private final HunterRoute route;

    public HunterReportRoute(HunterRoute route) {
        super("report-route");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterFrontier next = route.frontier == null ? route.next : route.frontier;
            route.runtime.display().pilotLines(List.of("Stage=" + route.stage() + " segment=" + (route.segment == null ? "none" : route.segment.id()),
                "Target=" + (route.target == null ? "none" : route.target.toShortString()) + " gap=" + route.gap,
                "Next frontier=" + (next == null ? "none" : next.id())));
            return new Running("reporting the route");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
