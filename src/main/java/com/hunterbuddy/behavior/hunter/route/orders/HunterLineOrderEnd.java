package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;

public final class HunterLineOrderEnd {
    private final HunterRouteRuntime runtime;

    public HunterLineOrderEnd(HunterRouteRuntime runtime) { this.runtime = runtime; }

    public void done(String reason, String shown) {
        runtime.log("MAP_ORDER kind=cross-cell state=done reason=line ended: " + reason);
        HunterMapOrders.ended(runtime.world().server(), shown);
    }

    public void clearSelection(String reason) {
        HunterMapSelection.clear(runtime.world().server());
        runtime.log("MAP_SELECTION_CLEARED reason=" + reason);
    }
}
