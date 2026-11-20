package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class Landing extends Decorator {
    public Landing(Node child) {
        super("landing", child);
    }

    @Override
    protected void onStart(TickContext ctx) {
        String owner = ctx.owner();
        ctx.outputs().flight().enterLanding(owner);
        activation().defer(() -> ctx.outputs().flight().leaveLanding(owner));
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return child().execute(ctx);
    }
}
