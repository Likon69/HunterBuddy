package com.hunterbuddy.behavior.nodes.mining;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.mining.MineSiteContext;
import com.hunterbuddy.behavior.mc.mining.StaircasePlan;

public final class PlanStaircase extends Node {
    private final MineSiteContext mine;

    public PlanStaircase(MineSiteContext mine) {
        super("plan-supported-staircase-to-verified-layer");
        this.mine = mine;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        try {
            mine.steps.clear();
            mine.steps.addAll(StaircasePlan.choose(mine));
            mine.save(ctx, "mine-site staircase planned");
            return Success.INSTANCE;
        } catch (IllegalStateException ex) {
            return fail(FailureCode.UNREACHABLE, ex.getMessage());
        }
    }
}
