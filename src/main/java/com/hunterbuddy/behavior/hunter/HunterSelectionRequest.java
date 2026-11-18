package com.hunterbuddy.behavior.hunter;

import java.util.Map;

final class HunterSelectionRequest {
    HunterMapOrders.Order order;
    Map<String, HunterTrailMap.Branch> branches = Map.of();
    HunterSelectionPlan plan;

    void clear() { order = null; branches = Map.of(); plan = null; }
}
