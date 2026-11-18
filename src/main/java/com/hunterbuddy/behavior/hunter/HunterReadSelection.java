package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class HunterReadSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;
    private CompletableFuture<Map<String, HunterTrailMap.Branch>> reading;

    HunterReadSelection(HunterRoute route, HunterSelectionRequest request) { super("read-selected-branch-metadata"); this.route = route; this.request = request; }

    @Override protected void onActionStart(TickContext ctx) { request.clear(); reading = null; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterMapOrders.Order order = HunterMapOrders.peekSelection(route.runtime.world().server());
            if (request.order == null) request.order = order;
            if (order == null || order != request.order) return fail(FailureCode.REFUSED, "selection replaced before planning");
            if (order.dimension() != route.dimension()) return fail(FailureCode.REFUSED, "other dimension");
            if (order.exits().isEmpty()) return fail(FailureCode.NO_OPTION, "empty selection");
            if (reading == null) reading = route.runtime.regions().selectionBranches(order.exits());
            if (!reading.isDone()) return new Running("reading selected branch metadata");
            request.branches = reading.join();
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
