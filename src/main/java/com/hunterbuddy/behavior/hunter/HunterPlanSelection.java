package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterPlanSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterPlanSelection(HunterRoute route, HunterSelectionRequest request) { super("plan-selected-branch-order"); this.route = route; this.request = request; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (HunterMapOrders.peekSelection(route.runtime.world().server()) != request.order) return fail(FailureCode.REFUSED, "selection replaced before planning");
            request.plan = HunterSelectionPlan.create(route.dimension(), request.order.exits(), request.branches,
                new HunterGroundPoint(route.player.x() / 16, route.player.z() / 16));
            HunterGrid grid = route.runtime.regions().grid();
            double factor = request.order.kind() == HunterMapOrders.Kind.CROSS_SELECTION ? route.dimension().project(1) : 1;
            int radius = HunterBitPlan.radius(grid == null ? 0 : grid.measuredVd, route.player.viewDistance(), HunterCourseSearch.VIEW_CHUNKS);
            HunterBitPlan.Result expanded = HunterBitPlan.expand(request.plan, request.branches, request.bits, factor, radius, route.runtime::log);
            request.plan = expanded.plan();
            request.branches = expanded.branches();
            route.runtime.log("SELECTION_PLAN ids=" + request.order.exits() + " order=" + request.plan.steps().stream()
                .map(step -> step.id() + ":" + (step.reverse() ? "reverse" : "forward")).toList());
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
