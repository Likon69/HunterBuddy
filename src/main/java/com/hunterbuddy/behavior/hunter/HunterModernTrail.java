package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.util.TrailHeading;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class HunterModernTrail {
    private final HunterSettings settings;
    private final TrailHeading heading = new TrailHeading();
    private final HunterTrailChunks chunks = new HunterTrailChunks();
    private final Deque<Long> arrivals = new ArrayDeque<>();
    private final Deque<Vec3d> trail = new ArrayDeque<>();
    private final Set<Long> seen = new HashSet<>();
    private final double initialYaw;
    private long found;
    private long observedTick = -1;
    private long observedMs = -1;
    private long aheadMs = -1;
    private Long lastAhead;

    public HunterModernTrail(HunterSettings settings, double yaw) {
        this.settings = settings;
        initialYaw = yaw;
        heading.reset(yaw);
    }

    public void receive(long key) {
        if (observedTick < 0) return;
        if (seen.add(key)) arrivals.addLast(key);
    }

    public void restartObservation() {
        observedTick = -1;
        observedMs = -1;
        aheadMs = -1;
        arrivals.clear();
    }

    public void observe(TickContext ctx, HunterGrid grid, HunterDimension dimension) {
        if (!ctx.sensors().gliding() || ctx.sensors().onGround()) {
            restartObservation();
            return;
        }
        if (observedTick < 0 || ctx.tick() - observedTick > 40) {
            arrivals.clear();
            aheadMs = ctx.nowMs();
        }
        observedTick = ctx.tick();
        observedMs = ctx.nowMs();
        boolean changed = false;
        while (!arrivals.isEmpty()) {
            long key = arrivals.removeFirst();
            if (!chunks.era(grid, dimension, HunterCell.x(key), HunterCell.z(key)).trail()) continue;
            Vec3d pos = new Vec3d(HunterCell.x(key) * 16.0 + 8.5, .5, HunterCell.z(key) * 16.0 + 8.5);
            TrailHeading.Verdict verdict = heading.judge(yaw(pos.x, pos.z, ctx.sensors()), 180, true, 110);
            if (verdict == TrailHeading.Verdict.OUTSIDE || verdict == TrailHeading.Verdict.BEHIND) continue;
            if (verdict == TrailHeading.Verdict.AHEAD) {
                aheadMs = ctx.nowMs();
                lastAhead = key;
            }
            while (trail.size() >= settings.integer("modern-trail-length")) trail.removeFirst();
            trail.addLast(pos);
            found++;
            changed = true;
        }
        if (changed) updateWanted(ctx.sensors());
        heading.turn(settings.decimal("modern-heading-turn-limit") / 20.0);
    }

    public double direction() { return Math.toRadians(heading.steady() + 90); }
    public Long lastAhead() { return lastAhead; }
    public boolean timedOut() {
        return aheadMs >= 0 && observedMs - aheadMs >= settings.integer("modern-chunk-found-timeout-ms");
    }

    private void updateWanted(Sensors sensors) {
        Vec3d player = new Vec3d(sensors.x(), sensors.y(), sensors.z());
        double sumX = 0;
        double sumZ = 0;
        double total = 0;
        for (Vec3d pos : trail) {
            double weight = TrailHeading.weight(Math.abs(heading.offset(yaw(pos.x, pos.z, sensors))),
                settings.decimal("modern-forward-weight-strength"), player.distanceTo(pos));
            sumX += pos.x * weight;
            sumZ += pos.z * weight;
            total += weight;
        }
        if (total <= 0) return;
        double wanted = yaw(sumX / total, sumZ / total, sensors);
        double initialWeight = settings.decimal("modern-start-direction-weight")
            * Math.max(0, 1 - found / (2.0 * settings.integer("modern-trail-length")));
        if (initialWeight > .01) wanted += MathHelper.wrapDegrees(initialYaw - wanted) * initialWeight;
        heading.setWanted(wanted);
    }

    private double yaw(double x, double z, Sensors sensors) {
        return Math.toDegrees(Math.atan2(z - sensors.z(), x - sensors.x())) - 90;
    }
}
