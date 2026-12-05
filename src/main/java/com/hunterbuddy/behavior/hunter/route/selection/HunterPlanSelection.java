package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;

final class HunterPlanSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterPlanSelection(HunterRoute route, HunterSelectionRequest request) { super("plan-selected-branch-order"); this.route = route; this.request = request; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (HunterMapOrders.peekSelection(route.runtime().world().server()) != request.order()) return fail(FailureCode.REFUSED, "selection replaced before planning");
            request.planFrom(route);
            route.runtime().log("SELECTION_PLAN ids=" + request.order().exits() + " order=" + request.plan().steps().stream()
                .map(step -> step.id() + ":" + (step.reverse() ? "reverse" : "forward")).toList());
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
