package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Objects;

final class HunterLineResume {
    private HunterLineResume() {}

    static String lost(HunterLineState saved, HunterDimension current, boolean lineActive) {
        if (saved.invalid() != null) return saved.invalid();
        if (saved.dimension() != current) return "other dimension";
        return lineActive ? "line already active" : null;
    }

    static String pendingCrossing(HunterLineState saved, HunterDimension current, HunterLineRun.CrossOrder crossOrder) {
        try {
            return crossOrder.apply(new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.of(saved.tracks().getFirst().id()),
                current, saved.cell()), saved.tracks(), saved.text());
        } catch (RuntimeException ex) { return "map not ready: " + Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()); }
    }
}
