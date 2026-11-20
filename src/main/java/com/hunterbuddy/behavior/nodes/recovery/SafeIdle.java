package com.hunterbuddy.behavior.nodes.recovery;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.trace.TraceReasons;
import java.util.Objects;
import java.util.function.Consumer;

public final class SafeIdle extends Node {
    private final Consumer<String> alert;
    private long started;
    private long frozenAtStart;
    private long elapsedMs;

    public SafeIdle(Consumer<String> alert) {
        super("safe-idle");
        this.alert = Objects.requireNonNull(alert);
    }

    @Override
    protected void onStart(TickContext ctx) {
        started = ctx.nowMs();
        frozenAtStart = ctx.clock().frozenMs();
        ctx.leases().releaseAll();
        ctx.announceIdle(this, alert);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (elapsedMs + ctx.nowMs() - started - (ctx.clock().frozenMs() - frozenAtStart) >= 30_000) return Success.INSTANCE;
        return new Running(TraceReasons.SAFE_IDLE);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        if (reason == ExitReason.PAUSED || reason == ExitReason.PREEMPTED) {
            elapsedMs += ctx.nowMs() - started - (ctx.clock().frozenMs() - frozenAtStart);
        } else elapsedMs = 0;
    }

    @Override
    protected void onReset() {
        elapsedMs = 0;
    }
}
