package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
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

    static void announce(HunterRouteRuntime runtime, int tracks, int track, int vertex, String zones) {
        runtime.log("LINE_RESUMED track=" + (track + 1) + "/" + tracks + " vertex=" + vertex + " " + zones);
        HunterMapOrders.running(runtime.world().server(), "selection resumed " + (track + 1) + "/" + tracks);
    }

    static void pendingResumed(HunterRouteRuntime runtime, HunterLineState saved) {
        runtime.log("LINE_PENDING_RESUMED tracks=" + saved.tracks().size());
        HunterMapOrders.running(runtime.world().server(), "selection resumed: waiting to cross");
    }

    static void lost(HunterRouteRuntime runtime, String reason) {
        runtime.log("LINE_LOST reason=" + reason);
        HunterMapOrders.refuse(runtime.world().server(), "selection lost: " + reason);
    }

    static String pendingCrossing(HunterLineState saved, HunterDimension current, HunterLineRun.CrossOrder crossOrder) {
        try {
            return crossOrder.apply(new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.of(saved.tracks().getFirst().id()),
                current, saved.cell()), saved.tracks(), saved.text());
        } catch (RuntimeException ex) { return "map not ready: " + Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()); }
    }
}
