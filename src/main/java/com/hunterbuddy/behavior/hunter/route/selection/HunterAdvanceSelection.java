package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterAdvanceSelection extends Action {
    private final HunterRoute route;
    private final boolean skipped;
    private final String reason;

    HunterAdvanceSelection(HunterRoute route, boolean skipped) { super(skipped ? "skip-selected-branch" : "complete-selected-branch"); this.route = route;
        this.skipped = skipped; this.reason = null; }

    HunterAdvanceSelection(HunterRoute route, String reason) { super("skip-selected-branch-" + reason.replace(' ', '-')); this.route = route;
        this.skipped = true; this.reason = reason; }

    @Override protected String target(TickContext ctx) { return route.selection().plan().index() + ":" + route.selection().plan().current().id(); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.selection().advance(skipped ? reason != null ? reason : route.runState().failure(ctx) : null);
        route.branchControl().clearBranch();
        return Success.INSTANCE;
    }
}
