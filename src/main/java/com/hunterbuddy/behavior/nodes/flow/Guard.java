package com.hunterbuddy.behavior.nodes.flow;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.Objects;
import java.util.function.BooleanSupplier;

public final class Guard extends Decorator {
    private Condition enter;
    private Condition stay;
    private BooleanSupplier available = () -> true;
    private int minTicks;
    private long started;
    private int failureCooldown;
    private boolean flightAware = true;
    private boolean entered;
    private long cooldownUntil;
    private long retryUntilTick;

    public Guard(Condition condition, Node child) {
        super("guard(" + condition.name() + ")", child);
        enter = Objects.requireNonNull(condition);
        stay = condition;
    }

    public Guard hold(int ticks) {
        requireInactive();
        if (ticks < 0) throw new IllegalArgumentException("negative guard hold");
        minTicks = ticks;
        return this;
    }

    public Guard enterWhen(Condition condition) {
        requireInactive();
        enter = Objects.requireNonNull(condition);
        return this;
    }

    public Guard stayWhile(Condition condition) {
        requireInactive();
        stay = Objects.requireNonNull(condition);
        return this;
    }

    public Guard availableWhen(BooleanSupplier condition) {
        requireInactive();
        available = Objects.requireNonNull(condition);
        return this;
    }

    public Guard onFailureCooldown(int ticks) {
        requireInactive();
        if (ticks < 0) throw new IllegalArgumentException("negative failure cooldown");
        failureCooldown = ticks;
        return this;
    }

    public void flightAware(boolean value) {
        requireInactive();
        flightAware = value;
    }

    private void requireInactive() {
        if (active()) throw new IllegalStateException("cannot configure an active Guard");
    }

    public boolean eligible(TickContext ctx) {
        if (!available.getAsBoolean()) return false;
        if (!flightAware && ctx.sensors().gliding()) return false;
        if (!active()) {
            boolean eligible = enter.test(ctx.sensors());
            if (!eligible) resumeRetries();
            return eligible && ctx.tick() >= retryUntilTick;
        }
        if (!entered) return false;
        if (ctx.tick() - started < minTicks) return true;
        return stay.test(ctx.sensors());
    }

    public boolean cooledDown(long tick) {
        return tick >= cooldownUntil;
    }

    public String diagnostic(TickContext ctx) {
        boolean condition = (active() ? stay : enter).test(ctx.sensors());
        return (active() ? stay : enter).name() + "=" + condition + " available=" + available.getAsBoolean()
            + " flightAllowed=" + (flightAware || !ctx.sensors().gliding()) + " cooldown=" + Math.max(0, cooldownUntil - ctx.tick())
            + " retry=" + Math.max(0, retryUntilTick - ctx.tick()) + " active=" + active() + " suspended=" + suspended();
    }

    public void failedAt(long tick) {
        cooldownUntil = tick + failureCooldown;
    }

    public void deferRetry(long untilTick) {
        if (active()) throw new IllegalStateException("cannot defer an active Guard");
        if (untilTick < 0) throw new IllegalArgumentException("negative retry deadline");
        retryUntilTick = untilTick;
    }

    public void resumeRetries() {
        retryUntilTick = 0;
    }

    @Override
    protected void onReset() {
        resumeRetries();
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) { started += ticks; }

    @Override
    protected void onStart(TickContext ctx) {
        entered = available.getAsBoolean() && ctx.tick() >= retryUntilTick
            && enter.test(ctx.sensors()) && (flightAware || !ctx.sensors().gliding());
        started = ctx.tick();
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (!eligible(ctx)) {
            child().halt(ctx, ExitReason.GUARD_LOST);
            return fail(FailureCode.GUARD_LOST, name());
        }
        return child().execute(ctx);
    }
}
