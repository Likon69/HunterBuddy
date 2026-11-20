package com.hunterbuddy.behavior.nodes.progress;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Objects;

public final class Progress extends Node {
    private final String reason;

    public Progress(String reason) {
        super("progress");
        this.reason = Objects.requireNonNull(reason);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        ctx.progress(reason);
        return Success.INSTANCE;
    }
}
