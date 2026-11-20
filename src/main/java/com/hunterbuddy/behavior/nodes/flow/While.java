package com.hunterbuddy.behavior.nodes.flow;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Objects;

public final class While extends Decorator {
    private final Condition condition;

    public While(Condition condition, Node child) {
        super("while(" + condition.name() + ")", child);
        this.condition = Objects.requireNonNull(condition);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (!condition.test(ctx.sensors())) {
            child().halt(ctx, ExitReason.GUARD_LOST);
            return fail(FailureCode.GUARD_LOST, condition.name());
        }
        return child().execute(ctx);
    }
}
