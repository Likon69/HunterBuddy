package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterLineBit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterSelectionRegions;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

final class HunterSelectionRequest {
    private HunterMapOrders.Order order;
    private Map<String, HunterTrailMap.Branch> branches = Map.of();
    private Map<String, List<HunterLineBit>> bits = Map.of();
    private HunterSelectionPlan plan;

    private int waited;
    private HunterSelectionPlanner.Plan computed;
    private HunterSelectionPlanner.Job<HunterSelectionPlanner.Plan> computing;
    private int planningTicks;
    private boolean logged;
    private CompletableFuture<HunterSelectionRegions.Data> reading;
    private HunterMapOrders.Order cellOrder;

    void clear() { order = null; branches = Map.of(); bits = Map.of(); plan = null; waited = 0; cancelPlanning(); if (reading != null) reading.cancel(true);
        computed = null; computing = null; reading = null; planningTicks = 0; logged = false; cellOrder = null; }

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

    void noteCellOrder(HunterMapOrders.Order value) { cellOrder = value; }

    int noteWaited() { return ++waited; }

    Map<String,List<HunterLineBit>> bits() { return java.util.Collections.unmodifiableMap(bits); }
    Map<String,HunterTrailMap.Branch> branches() { return java.util.Collections.unmodifiableMap(branches); }
    HunterMapOrders.Order order() { return order; }
    HunterSelectionPlan plan() { return plan; }

    void begin(HunterMapOrders.Order selected) { order = selected; }

    void readMetadata(java.util.concurrent.CompletableFuture<Map<String, HunterTrailMap.Branch>> reading,
                      java.util.concurrent.CompletableFuture<Map<String, List<HunterLineBit>>> readingBits) {
        branches = reading.join();
        bits = readingBits.join();
    }

    void planFrom(HunterRoute route) {
        plan = HunterSelectionPlan.create(route.session().dimension(), order.exits(), branches,
            new HunterGroundPoint(route.player().x() / 16, route.player().z() / 16));
    }

    void expand(HunterBitPlan.Result expanded) { plan = expanded.plan(); branches = expanded.branches(); }
}
