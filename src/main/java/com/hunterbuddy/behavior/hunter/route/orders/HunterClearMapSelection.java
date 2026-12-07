package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterClearMapSelection extends Action {
    private final HunterLineOrderEnd orderEnd;
    private final String reason;

    public HunterClearMapSelection(HunterRoute route, String reason) {
        super("clear-map-selection");
        this.orderEnd = new HunterLineOrderEnd(route.runtime());
        this.reason = reason;
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        orderEnd.clearSelection(reason);
        return Success.INSTANCE;
    }
}
