package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterRelaunchSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionProgress progress;

    HunterRelaunchSelection(HunterRoute route, HunterSelectionProgress progress) { super("relaunch-selected-branch-flight"); this.route = route; this.progress = progress; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        route.runtime().log("STALL_RELAUNCH selection branch=" + route.selection().plan().current().id() + " stalledTicks=" + progress.stalledTicks());
        route.pilot().restartStall();
        ctx.transitions().progress();
        progress.relaunch(ctx.sensors());
        return Success.INSTANCE;
    }
}
