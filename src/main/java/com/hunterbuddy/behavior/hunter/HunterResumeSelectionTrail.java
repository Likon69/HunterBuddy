package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;

final class HunterResumeSelectionTrail extends Action {
    private final HunterRoute route;

    HunterResumeSelectionTrail(HunterRoute route) { super("resume-selected-trail-for-map-order"); this.route = route; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        if (route.following()) return Success.INSTANCE;
        List<Long> line = route.selection.line();
        HunterSelectionPlan plan = route.selection.plan();
        Long anchor = line.isEmpty() ? plan.steps().get(Math.min(plan.index(), plan.steps().size() - 1)).start()
            : line.get(Math.min(plan.vertex(), line.size() - 1));
        if (anchor == null) return fail(FailureCode.UNREACHABLE, "selected branch has no path to resume");
        route.resumeBand(anchor, route.heading);
        route.runtime.log("SELECTION_HANDOFF reason=replaced-by-map-order following=" + route.following());
        return Success.INSTANCE;
    }
}
