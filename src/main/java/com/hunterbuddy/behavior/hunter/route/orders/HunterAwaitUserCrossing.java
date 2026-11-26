package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterAwaitUserCrossing extends Action {
    public HunterAwaitUserCrossing() {
        super("await-user-crossing-start");
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) { return new Running("the ordered crossing is about to start: no frontier and no search"); }
}
