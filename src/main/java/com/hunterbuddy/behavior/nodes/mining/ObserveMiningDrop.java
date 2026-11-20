package com.hunterbuddy.behavior.nodes.mining;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.mining.MineSiteContext;

public final class ObserveMiningDrop extends Action {
    private final MineSiteContext mine;
    private int ticks;

    public ObserveMiningDrop(MineSiteContext mine) {
        super("observe-real-server-mining-drops");
        this.mine = mine;
        limit(120);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        ticks = 0;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (!mine.facts.broken) return fail(FailureCode.NOT_CONFIRMED, "drop observation requires a confirmed break");
        if (!mine.receipt.observe() && ticks++ < 100) return new Running("waiting for dropped entity or inventory update");
        mine.save(ctx, "mine-site drops observed");
        return Success.INSTANCE;
    }
}
