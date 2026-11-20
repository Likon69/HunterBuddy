package com.hunterbuddy.behavior.nodes.timing;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;

import java.util.Objects;
import java.util.function.Supplier;

public final class Timeout extends Decorator {
    private final int limit;
    private final String reason;
    private int ticks;
    private final Supplier<?> leg;
    private Object lastLeg;
    private boolean resume;

    public Timeout(int ticks, Node child) {
        this(ticks, (String) null, child);
    }

    public Timeout(int ticks, String reason, Node child) {
        this(ticks, reason, null, child);
    }

    public Timeout(int ticks, Supplier<?> leg, Node child) {
        this(ticks, null, leg, child);
    }

    private Timeout(int ticks, String reason, Supplier<?> leg, Node child) {
        super("timeout(" + ticks + ")", child);
        if (ticks < 1) throw new IllegalArgumentException("Timeout must be positive");
        limit = ticks;
        this.reason = reason;
        this.leg = leg;
    }

    @Override
    protected void onStart(TickContext ctx) {
        if (!resume) ticks = 0;
        resume = false;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (leg != null) {
            Object current = leg.get();
            if (!Objects.equals(current, lastLeg)) {
                ticks = 0;
                lastLeg = current;
            }
        }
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
        lastLeg = null;
        resume = false;
    }

    public int remainingTicks() {
        return active() ? Math.max(0, limit - ticks) : 0;
    }
}
