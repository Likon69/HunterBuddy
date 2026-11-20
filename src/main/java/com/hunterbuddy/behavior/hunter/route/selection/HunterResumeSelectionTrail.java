package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.List;

final class HunterResumeSelectionTrail extends Action {
    private final HunterRoute route;

    HunterResumeSelectionTrail(HunterRoute route) { super("resume-selected-trail-for-map-order"); this.route = route; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        if (route.branch().following()) return Success.INSTANCE;
        List<Long> line = route.selection().line();
        HunterSelectionPlan plan = route.selection().plan();
        Long anchor = line.isEmpty() ? plan.steps().get(Math.min(plan.index(), plan.steps().size() - 1)).start()
            : line.get(Math.min(plan.vertex(), line.size() - 1));
        if (anchor == null) return fail(FailureCode.UNREACHABLE, "selected branch has no path to resume");
        route.branchControl().resumeBand(anchor, route.branch().heading());
        route.runtime().log("SELECTION_HANDOFF reason=replaced-by-map-order following=" + route.branch().following());
        return Success.INSTANCE;
    }
}
