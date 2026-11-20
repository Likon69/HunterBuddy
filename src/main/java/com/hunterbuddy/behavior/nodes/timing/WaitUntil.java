package com.hunterbuddy.behavior.nodes.timing;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Objects;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;

public final class WaitUntil extends Decorator {
    private final Condition condition;
    private final int limit;
    private int waiting;
    private boolean ready;
    private long startedMs;

    public WaitUntil(Condition condition, int timeoutTicks) {
        this(condition, timeoutTicks, new Succeed());
    }

    public WaitUntil(Condition condition, int timeoutTicks, Node child) {
        super("wait(" + condition.name() + ")", child);
        if (timeoutTicks < 1) throw new IllegalArgumentException("WaitUntil must be bounded");
        this.condition = Objects.requireNonNull(condition);
        limit = timeoutTicks;
    }

    @Override
    protected void onStart(TickContext ctx) {
        waiting = 0;
        ready = false;
        startedMs = ctx.nowMs();
    }

    public long elapsedMs(TickContext ctx) {
        return Math.max(0, ctx.nowMs() - startedMs);
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) { startedMs += ms; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (!ready) {
            ready = condition.test(ctx.sensors());
            if (!ready) {
                if (++waiting >= limit) return fail(FailureCode.TIMEOUT, "waiting limit=" + limit);
                return new Running("waiting " + condition.name());
            }
        }
        return child().execute(ctx);
    }
}
