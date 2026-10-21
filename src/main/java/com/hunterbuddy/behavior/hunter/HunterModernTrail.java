package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.util.TrailHeading;

public final class HunterModernTrail {
    private final HunterSettings settings;
    private final TrailHeading heading = new TrailHeading();
    private HunterVisibleTrail view;
    private Long observedCell;
    private long observedTick = -20;

    public HunterModernTrail(HunterSettings settings, double yaw) {
        this.settings = settings;
        heading.reset(yaw);
    }

    public boolean observe(TickContext ctx, HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                           int radius, HunterTuning tuning) {
        long cell = HunterCell.key(ctx.sensors().feetX() >> 4, ctx.sensors().feetZ() >> 4);
        if (view != null && observedCell != null && observedCell == cell && ctx.tick() - observedTick < 20) return false;
        view = new HunterVisibleTrail(grid, dimension, navigation, ctx.sensors().x(), ctx.sensors().z(),
            Math.toRadians(heading.steady() + 90), radius, tuning, settings.integer("modern-follow-chunks"), settings.integer("modern-memory-chunks"));
        observedCell = cell;
        observedTick = ctx.tick();
        return true;
    }

    public HunterVisibleTrail view() { return view; }

    public double turnToward(long cell, Sensors sensors) {
        double wanted = Math.toDegrees(Math.atan2(HunterCell.z(cell) * 16.0 + 8 - sensors.z(), HunterCell.x(cell) * 16.0 + 8 - sensors.x())) - 90;
        heading.setWanted(wanted);
        return Math.toRadians(heading.turn(settings.decimal("modern-heading-turn-limit") / 20.0) + 90);
    }
}
