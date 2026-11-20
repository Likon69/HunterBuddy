package com.hunterbuddy.behavior.nodes.recovery;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Set;

public final class ForceSuccess extends Decorator {
    private Set<FailureCode> codes;

    public ForceSuccess(Node child) {
        super("force-success", child);
    }

    public ForceSuccess only(FailureCode... codes) {
        if (active()) throw new IllegalStateException("cannot configure an active ForceSuccess");
        this.codes = Set.of(codes);
        return this;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Running) return result;
        if (result instanceof Failure failure && codes != null && !codes.contains(failure.code())) return failure;
        return Success.INSTANCE;
    }
}
