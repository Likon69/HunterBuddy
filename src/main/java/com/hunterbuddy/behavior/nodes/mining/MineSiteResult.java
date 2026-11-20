package com.hunterbuddy.behavior.nodes.mining;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.mining.MineSiteContext;

public final class MineSiteResult extends Decorator {
    private final MineSiteContext mine;

    public MineSiteResult(MineSiteContext mine, Node child) {
        super("mining-result-with-exact-cause", child);
        this.mine = mine;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure && !mine.failure.isEmpty()) return fail(FailureCode.UNREACHABLE, mine.failure);
        return result;
    }
}
