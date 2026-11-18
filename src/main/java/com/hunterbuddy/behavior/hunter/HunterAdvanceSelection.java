package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterAdvanceSelection extends Action {
    private final HunterRoute route;
    private final boolean skipped;

    HunterAdvanceSelection(HunterRoute route, boolean skipped) { super(skipped ? "skip-selected-branch" : "complete-selected-branch"); this.route = route; this.skipped = skipped; }

    @Override protected String target(TickContext ctx) { return route.selection.plan().index() + ":" + route.selection.plan().current().id(); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.selection.advance(skipped ? route.failure(ctx) : null);
        route.clearBranch();
        return Success.INSTANCE;
    }
}
