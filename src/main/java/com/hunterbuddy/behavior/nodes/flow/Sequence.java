package com.hunterbuddy.behavior.nodes.flow;

import com.hunterbuddy.behavior.core.runtime.Composite;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class Sequence extends Composite {
    private int index;
    private boolean resumable;
    private boolean resume;

    public Sequence(String name, Node... children) {
        super(name, children);
    }

    public Sequence resumable() {
        if (active()) throw new IllegalStateException("cannot configure an active Sequence");
        resumable = true;
        return this;
    }

    @Override
    protected void onStart(TickContext ctx) {
        if (!resume) index = 0;
        resume = false;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        while (index < children().size()) {
            NodeResult result = children().get(index).execute(ctx);
            if (result instanceof Running) return result;
            if (result instanceof Failure failure) return fail(failure.code(), name() + ": " + failure.reason());
            index++;
        }
        return Success.INSTANCE;
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        resume = resumable && (reason == ExitReason.PREEMPTED || reason == ExitReason.PAUSED);
        if (!resume) index = 0;
    }

    @Override
    protected void onReset() {
        index = 0;
        resume = false;
    }
}
