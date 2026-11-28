package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterTimedBranch extends Decorator {
    private final String stage;

    public HunterTimedBranch(String stage, Node child) {
        super("timed(" + stage + ")", child);
        this.stage = stage;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        HunterTickClock.stage("before:" + stage);
        NodeResult result = child().execute(ctx);
        HunterTickClock.stage(stage);
        return result;
    }
}
