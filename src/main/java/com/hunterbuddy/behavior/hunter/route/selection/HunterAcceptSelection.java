package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;

final class HunterAcceptSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterAcceptSelection(HunterRoute route, HunterSelectionRequest request) { super("accept-selection-order"); this.route = route; this.request = request; }

    private void aim(HunterSelectionPlan plan) {
        if (plan.index() >= plan.steps().size()) return;
        HunterSelectionPlan.Step step = plan.steps().get(plan.index());
        if (step.start() != null && step.end() != null) route.acquisition().aimMission(step.start(), step.end(), "selection");
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            String server = route.runtime().world().server();
            if (HunterMapOrders.peekSelection(server) != request.order()) return fail(FailureCode.REFUSED, "selection replaced before activation");
            HunterMapOrders.takeSelection(server);
            route.lineRun().detour().yieldToOrder();
            boolean replaced = route.selection().active();
            route.selection().cancel("replaced");
            route.pilot().cancelMapOrder();
            HunterBranchRequest.cancel(route.runtime().world().server());
            route.lineRun().cancelLine();
            route.search().end("FOLLOW_SELECTION");
            aim(request.plan());
            route.selection().install(request.plan(), request.branches());
            if (replaced) route.selection().showRunning("selection planned " + request.plan().steps().size() + ": replaced previous selection");
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
