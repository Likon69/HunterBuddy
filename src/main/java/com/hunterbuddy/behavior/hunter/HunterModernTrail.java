package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.util.TrailHeading;

public final class HunterModernTrail {
    private final HunterSettings settings;
    private final TrailHeading trailHeading = new TrailHeading();
    private final HunterProbeDistance straightProbe = new HunterProbeDistance();
    private final HunterProbeDistance awayProbe = new HunterProbeDistance();
    private boolean highwayProbe;
    private boolean arrival;
    private HunterVisibleTrail view;
    private Long observedCell;
    private long observedTick = -20;

    public HunterModernTrail(HunterSettings settings, double direction) {
        this(settings, direction, false);
    }

    public HunterModernTrail(HunterSettings settings, double direction, boolean arrival) {
        this.settings = settings;
        this.arrival = arrival;
        trailHeading.reset(Math.toDegrees(direction) - 90);
    }

    public boolean observe(TickContext ctx, HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                           int radius, HunterTuning tuning) {
        long cell = HunterCell.key(ctx.sensors().feetX() >> 4, ctx.sensors().feetZ() >> 4);
        if (view != null && observedCell != null && observedCell == cell && ctx.tick() - observedTick < 20) return false;
        view = new HunterVisibleTrail(grid, dimension, navigation, ctx.sensors().x(), ctx.sensors().z(),
            steadyHeading(), radius, tuning, settings.integer("modern-follow-chunks"), settings.integer("modern-memory-chunks"), arrival);
        if (arrival && view.chosen() != null) {
            trailHeading.reset(Math.toDegrees(view.chosen().heading()) - 90);
            arrival = false;
        }
        double wanted = view.averageHeading();
        if (Double.isFinite(wanted)) setWanted(wanted);
        if (!view.lost()) {
            highwayProbe = false;
            straightProbe.reset();
            awayProbe.reset();
        }
        observedCell = cell;
        observedTick = ctx.tick();
        return true;
    }

    public HunterVisibleTrail view() { return view; }
    public double steadyHeading() { return Math.toRadians(trailHeading.steady() + 90); }
    public boolean probing() { return highwayProbe; }
    public boolean straightStarted() { return straightProbe.started(); }
    public boolean awayStarted() { return awayProbe.started(); }
    public boolean straightDue() { return onlyTowardHighway() && straightProbe.distance() < probeLimit(); }
    public boolean awayDue() { return onlyTowardHighway() && straightProbe.distance() >= probeLimit() && awayProbe.distance() < probeLimit(); }
    public boolean probesExhausted() { return straightProbe.distance() >= probeLimit() && awayProbe.distance() >= probeLimit(); }

    public void noteStraightProbe(TickContext ctx) {
        highwayProbe = true;
        straightProbe.observe(ctx);
    }

    public void noteAwayProbe(TickContext ctx) {
        highwayProbe = true;
        awayProbe.observe(ctx);
        if (probesExhausted()) highwayProbe = false;
    }

    public void setWanted(double direction) { trailHeading.setWanted(Math.toDegrees(direction) - 90); }

    public double turn() {
        return Math.toRadians(trailHeading.turn(settings.decimal("modern-heading-turn-limit") / 20.0) + 90);
    }

    private boolean onlyTowardHighway() { return !probesExhausted() && (highwayProbe || view != null && view.onlyTowardHighway()); }
    private double probeLimit() { return settings.integer("modern-probe-chunks") * 16.0; }
}
