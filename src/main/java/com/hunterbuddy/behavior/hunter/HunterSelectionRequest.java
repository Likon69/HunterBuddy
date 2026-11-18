package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Map;

final class HunterSelectionRequest {
    HunterMapOrders.Order order;
    Map<String, HunterTrailMap.Branch> branches = Map.of();
    Map<String, List<HunterLineBit>> bits = Map.of();
    HunterSelectionPlan plan;

    void clear() { order = null; branches = Map.of(); bits = Map.of(); plan = null; }
}
