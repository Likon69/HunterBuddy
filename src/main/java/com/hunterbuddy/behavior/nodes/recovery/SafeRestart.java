package com.hunterbuddy.behavior.nodes.recovery;

import com.hunterbuddy.behavior.bot.RestartLimit;
import com.hunterbuddy.behavior.core.runtime.Composite;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.RestartBudget;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.trace.Kind;
import com.hunterbuddy.behavior.trace.TraceReasons;
import java.util.Objects;
import java.util.function.Consumer;
import com.hunterbuddy.HunterBuddyAddon;
import java.util.function.Supplier;

public final class SafeRestart extends Composite {
    private final RestartBudget restarts;
    private final Supplier<RestartLimit> limit;
    private boolean restartReady;
    private boolean waiting;

    public SafeRestart(Consumer<String> alert, RestartBudget restarts, Supplier<RestartLimit> limit) {
        super("safe-restart", new SafeIdle(alert), new StopBot("automatic restart limit reached"));
        this.restarts = Objects.requireNonNull(restarts);
        this.limit = Objects.requireNonNull(limit);
    }

    @Override
    protected void onStart(TickContext ctx) {
        restartReady = false;
        waiting = false;
    }

    @Override
    protected void onReset() {
        restartReady = false;
        waiting = false;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (waiting) return waitForWindow(ctx);
        NodeResult result = children().getFirst().execute(ctx);
        if (!(result instanceof Success)) return result;
        if (restarts.tryRestart(ctx.nowMs())) return restart(ctx, result);
        if (limit.get() == RestartLimit.STOP) return children().get(1).execute(ctx);
        waiting = true;
        HunterBuddyAddon.LOG.info("HunterBot RESTART_WAIT waitMs={}", restarts.waitMillis(ctx.nowMs()));
        ctx.event(this, Kind.BOT, null, TraceReasons.RESTART_WAIT, "waiting=restart-window");
        return new Running(TraceReasons.RESTART_WAIT);
    }

    private NodeResult waitForWindow(TickContext ctx) {
        if (!restarts.tryRestart(ctx.nowMs())) return new Running(TraceReasons.RESTART_WAIT);
        waiting = false;
        return restart(ctx, Success.INSTANCE);
    }

    private NodeResult restart(TickContext ctx, NodeResult result) {
        restartReady = true;
        HunterBuddyAddon.LOG.info("HunterBot SAFE_RESTART source={} restartsInTheHour={}", hook() == Hook.RECOVERY ? "recovery" : "idle", restarts.count());
        ctx.event(this, Kind.BOT, null, TraceReasons.RESTART, hook() == Hook.RECOVERY ? "level=4" : "source=idle");
        return result;
    }

    public boolean restartReady() {
        return restartReady;
    }
}
