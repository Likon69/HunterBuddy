package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.trail.map.HunterLineBit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class HunterReadSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;
    private CompletableFuture<Map<String, HunterTrailMap.Branch>> reading;
    private CompletableFuture<Map<String, List<HunterLineBit>>> readingBits;

    HunterReadSelection(HunterRoute route, HunterSelectionRequest request) { super("read-selected-branch-metadata"); this.route = route; this.request = request; }

    @Override protected void onActionStart(TickContext ctx) { request.clear(); reading = null; readingBits = null; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterMapOrders.Order order = HunterMapOrders.peekSelection(route.runtime().world().server());
            if (request.order() == null) request.begin(order);
            if (order == null || order != request.order()) return fail(FailureCode.REFUSED, "selection replaced before planning");
            if (order.dimension() != route.session().dimension()) return fail(FailureCode.REFUSED, "other dimension");
            if (order.exits().isEmpty()) return fail(FailureCode.NO_OPTION, "empty selection");
            if (reading == null) reading = route.runtime().regions().selectionBranches(order.exits());
            if (!reading.isDone()) return new Running("reading selected branch metadata");
            if (readingBits == null) readingBits = route.runtime().regions().selectionBits(order.exits());
            if (!readingBits.isDone()) return new Running("reading selected branch bits");
            request.readMetadata(reading, readingBits);
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
