package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterArmAnchorReturn extends Action {
    private final HunterRoute route;

    public HunterArmAnchorReturn(HunterRoute route) {
        super("arm-anchor-return");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.armAnchorReturn();
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
