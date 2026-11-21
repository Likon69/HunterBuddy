package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCourseSearch;

final class HunterPlanSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterPlanSelection(HunterRoute route, HunterSelectionRequest request) { super("plan-selected-branch-order"); this.route = route; this.request = request; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (HunterMapOrders.peekSelection(route.runtime().world().server()) != request.order()) return fail(FailureCode.REFUSED, "selection replaced before planning");
            request.planFrom(route);
            if (!request.order().entry()) {
                HunterGrid grid = route.runtime().regions().grid();
                double factor = request.order().kind() == HunterMapOrders.Kind.CROSS_SELECTION ? route.session().dimension().project(1) : 1;
                int radius = HunterBitPlan.radius(grid == null ? 0 : grid.measuredVd(), route.player().viewDistance(), HunterCourseSearch.VIEW_CHUNKS);
                HunterBitPlan.Result expanded = HunterBitPlan.expand(request.plan(), request.branches(), request.bits(), factor, radius, route.runtime()::log);
                request.expand(expanded);
            }
            route.runtime().log("SELECTION_PLAN ids=" + request.order().exits() + " order=" + request.plan().steps().stream()
                .map(step -> step.id() + ":" + (step.reverse() ? "reverse" : "forward")).toList());
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
