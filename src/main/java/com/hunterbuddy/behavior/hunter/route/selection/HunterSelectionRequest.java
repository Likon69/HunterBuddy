package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterSelectionRegions;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

final class HunterSelectionRequest {
    private HunterMapOrders.Order order;
    private Map<String, HunterTrailMap.Branch> branches = Map.of();
    private HunterSelectionPlan plan;

    private int waited;
    private HunterSelectionPlanner.Plan computed;
    private HunterSelectionPlanner.Job<HunterSelectionPlanner.Plan> computing;
    private int planningTicks;
    private boolean logged;
    private CompletableFuture<HunterSelectionRegions.Data> reading;
    private HunterMapOrders.Order cellOrder;
    private LongPredicate plannerTrail;
    private HunterMapOrders.Order approachedFor;

    void clear() { order = null; branches = Map.of(); plan = null; waited = 0; cancelPlanning(); if (reading != null) reading.cancel(true);
        computed = null; computing = null; reading = null; planningTicks = 0; logged = false; cellOrder = null; plannerTrail = null; }

    void cancelPlanning() { if (computing != null) computing.cancel(); }

    HunterSelectionRegions.Data fileData(Supplier<CompletableFuture<HunterSelectionRegions.Data>> start) {
        if (reading == null) reading = start.get();
        return reading.isDone() ? reading.join() : null;
    }

    int notePlanningTick() { return ++planningTicks; }

    int planningTicks() { return planningTicks; }

    HunterSelectionPlanner.Plan plan(Supplier<HunterSelectionPlanner.Job<HunterSelectionPlanner.Plan>> start) {
        if (computed != null) return computed;
        if (computing == null) computing = start.get();
        if (!computing.done()) return null;
        computed = computing.join();
        return computed;
    }

    HunterSelectionPlanner.Plan computedPlan() { return computed; }

    boolean noteLogged() {
        boolean before = logged;
        logged = true;
        return before;
    }

    HunterMapOrders.Order cellOrder() { return cellOrder; }

    LongPredicate plannerTrail() { return plannerTrail; }

    LongPredicate startTrail(HunterRoute route) { return plannerTrail == null ? route.navigation()::trailCell : plannerTrail.or(route.navigation()::trailCell); }

    boolean approached(HunterMapOrders.Order selected) { return selected != null && approachedFor == selected; }

    void noteApproach(HunterMapOrders.Order selected) { approachedFor = selected; }

    void notePlannerTrail(LongPredicate value) { plannerTrail = value; }

    void noteCellOrder(HunterMapOrders.Order value) { cellOrder = value; }

    int noteWaited() { return ++waited; }

    Map<String,HunterTrailMap.Branch> branches() { return java.util.Collections.unmodifiableMap(branches); }
    HunterMapOrders.Order order() { return order; }
    HunterSelectionPlan plan() { return plan; }

    void begin(HunterMapOrders.Order selected) { order = selected; }

    void readMetadata(java.util.concurrent.CompletableFuture<Map<String, HunterTrailMap.Branch>> reading) {
        branches = reading.join();
    }

    void planFrom(HunterRoute route) { plan = HunterSelectionPlan.create(order.dimension(), order.exits(), branches, here(route)); }

    HunterGroundPoint here(HunterRoute route) {
        double toSelected = order.dimension() == route.session().dimension() ? 1 : route.session().dimension().project(1);
        return new HunterGroundPoint(route.player().x() / 16 * toSelected, route.player().z() / 16 * toSelected);
    }

}
