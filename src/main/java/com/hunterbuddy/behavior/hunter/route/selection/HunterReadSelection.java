package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class HunterReadSelection extends Action {
    private static final int WAIT_NOTE_TICKS = 100;
    private final HunterRoute route;
    private final HunterSelectionRequest request;
    private CompletableFuture<Map<String, HunterTrailMap.Branch>> reading;
    private HunterMapOrders.Order readFor;
    private long startedAt;
    private long notedWindows;

    HunterReadSelection(HunterRoute route, HunterSelectionRequest request) { super("read-selected-branch-metadata"); this.route = route; this.request = request; }

    @Override protected void onActionStart(TickContext ctx) {
        HunterMapOrders.Order current = HunterMapOrders.peekSelection(route.runtime().world().server());
        if (!(request.approached(current) && request.order() == current)) request.clear();
        keepReadsOf(current);
        startedAt = ctx.tick();
        notedWindows = 0;
    }

    void keepReadsOf(HunterMapOrders.Order current) {
        if (readFor == current) return;
        reading = null;
        readFor = null;
    }

    private NodeResult waiting(TickContext ctx, String stage) {
        long waited = ctx.tick() - startedAt;
        if (waited / WAIT_NOTE_TICKS > notedWindows) {
            notedWindows = waited / WAIT_NOTE_TICKS;
            route.runtime().log("SELECTION_READ_WAIT stage=" + stage + " waitedTicks=" + waited);
        }
        return new Running("reading selected branch " + stage);
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterMapOrders.Order order = HunterMapOrders.peekSelection(route.runtime().world().server());
            if (request.order() == null) request.begin(order);
            if (order == null || order != request.order()) return fail(FailureCode.REFUSED, "selection replaced before planning");
            if (order.dimension() != route.session().dimension() && order.kind() != HunterMapOrders.Kind.CROSS_SELECTION) return fail(FailureCode.REFUSED, "other dimension");
            if (order.exits().isEmpty()) return fail(FailureCode.NO_OPTION, "empty selection");
            if (reading == null) { reading = route.runtime().regions().selectionBranches(order.exits(), order.dimension()); readFor = order; }
            if (!reading.isDone()) return waiting(ctx, "metadata");
            request.readMetadata(reading);
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
