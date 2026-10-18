package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterCheckNavigate extends Decorator {
    public HunterCheckNavigate(HunterCheckContext check) {
        super("hunter-check-navigate", HunterTravel.build(check.route, () -> check.nether.block(), false));
    }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }
}
