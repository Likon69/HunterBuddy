package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterLineBit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;
import java.util.Map;

final class HunterSelectionRequest {
    private HunterMapOrders.Order order;
    private Map<String, HunterTrailMap.Branch> branches = Map.of();
    private Map<String, List<HunterLineBit>> bits = Map.of();
    private HunterSelectionPlan plan;

    void clear() { order = null; branches = Map.of(); bits = Map.of(); plan = null; }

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
        if (order.entry()) {
            plan = HunterSelectionPlan.fromEntry(route.session().dimension(), order.exits().getFirst(), branches, order.cell(), order.entryHeading());
            return;
        }
        plan = HunterSelectionPlan.create(route.session().dimension(), order.exits(), branches,
            new HunterGroundPoint(route.player().x() / 16, route.player().z() / 16));
    }

    void expand(HunterBitPlan.Result expanded) { plan = expanded.plan(); branches = expanded.branches(); }
}
