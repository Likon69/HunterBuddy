package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailProgress;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterTrailProgressTracker {
    private final HunterRoute route;
    private static final long TRAIL_PROGRESS_TICKS = 60 * 20L;
    private double trailStartX = Double.NaN;
    private double trailStartZ = Double.NaN;
    private double trailMaximum;
    private double trailProven;
    private long trailGainAt = -1;
    private long trailObservedAt = -1;

    public HunterTrailProgressTracker(HunterRoute route) { this.route = route; }

    public HunterTrailProgress trailProgress() {
        return new HunterTrailProgress(Double.isNaN(trailStartX) ? null : trailStartX, Double.isNaN(trailStartZ) ? null : trailStartZ,
            trailMaximum, trailProven, trailGainAt < 0 ? null : route.runState().clockTick() - trailGainAt,
                trailObservedAt < 0 ? null : route.runState().clockTick() - trailObservedAt);
    }

    public void restoreTrailProgress(HunterTrailProgress progress) {
        trailStartX = progress.startX() == null ? Double.NaN : progress.startX();
        trailStartZ = progress.startZ() == null ? Double.NaN : progress.startZ();
        trailMaximum = progress.maximum();
        trailProven = progress.proven();
        trailGainAt = progress.gainAge() == null ? -1 : route.runState().clockTick() - progress.gainAge();
        trailObservedAt = progress.observedAge() == null ? -1 : route.runState().clockTick() - progress.observedAge();
    }

    public void resetTrailProgress() {
        trailStartX = Double.NaN;
        trailStartZ = Double.NaN;
        trailMaximum = 0;
        trailProven = 0;
        trailGainAt = -1;
        trailObservedAt = -1;
    }

    void noteTrailProgress(TickContext ctx) {
        if (route.branch().lastKnown() == null || route.branch().frontierChosen()) return;
        if (trailGainAt < 0 || trailObservedAt >= 0 && ctx.tick() - trailObservedAt > 40) trailGainAt = ctx.tick();
        trailObservedAt = ctx.tick();
        double gained = route.branch().modernTrail() == null ? 0 : route.branch().modernTrail().gain(ctx.tick());
        if (gained <= 0) return;
        trailMaximum += gained / 16;
        if (trailMaximum - trailProven < 1) return;
        trailProven = trailMaximum;
        trailGainAt = ctx.tick();
        ctx.progress("hunter trail advance=" + trailMaximum + " chunks");
    }

    public long trailProgressTicks() { return TRAIL_PROGRESS_TICKS; }

    public long trailGainAt() { return trailGainAt; }

}
