package com.hunterbuddy.behavior.nodes.recovery;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class Fail extends Node {
    private final Failure result;

    public Fail(FailureCode code, String reason) {
        super("fail");
        result = new Failure(code, reason);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return result;
    }
}
