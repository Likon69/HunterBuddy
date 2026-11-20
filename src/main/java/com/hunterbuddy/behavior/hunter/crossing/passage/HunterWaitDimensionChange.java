package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterWaitDimensionChange extends Action {
    public HunterWaitDimensionChange(HunterCheckContext check) {
        super("wait-dimension-change");
        limit(check.route().settings().integer("portal-stage-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) { return new Running("waiting inside portal for dimension change"); }
}
