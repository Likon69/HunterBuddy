package com.hunterbuddy.behavior.nodes.recovery;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class Succeed extends Node {
    public Succeed() {
        super("succeed");
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return Success.INSTANCE;
    }
}
