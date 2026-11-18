package com.hunterbuddy.behavior.nodes;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;

public final class Timeout extends Decorator {
    private final int limit;
    private final String reason;
    private int ticks;
    private boolean resume;

    public Timeout(int ticks, Node child) {
        this(ticks, null, child);
    }

    public Timeout(int ticks, String reason, Node child) {
        super("timeout(" + ticks + ")", child);
        if (ticks < 1) throw new IllegalArgumentException("Timeout must be positive");
        limit = ticks;
        this.reason = reason;
    }

    @Override
    protected void onStart(TickContext ctx) {
        if (!resume) ticks = 0;
        resume = false;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (ticks++ >= limit) {
            child().halt(ctx, ExitReason.ABORTED);
            return fail(FailureCode.TIMEOUT, reason == null ? "limit=" + limit : reason);
        }
        return child().execute(ctx);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        resume = reason == ExitReason.PAUSED || reason == ExitReason.PREEMPTED;
    }

    @Override
    protected void onReset() {
        ticks = 0;
        resume = false;
    }

    public int remainingTicks() {
        return active() ? Math.max(0, limit - ticks) : 0;
    }
}
