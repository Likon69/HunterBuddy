package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterCheckReturn extends Decorator {
    public HunterCheckReturn(HunterCheckContext check) { super("hunter-check-return", new HunterPortalPassage(check, HunterDimension.NETHER)); }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }
}
