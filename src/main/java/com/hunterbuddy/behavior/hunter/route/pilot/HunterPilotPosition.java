package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailCourse;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCourseSearch;
import net.minecraft.util.math.BlockPos;

public final class HunterPilotPosition {
    private final HunterRouteRuntime runtime;
    private final HunterSettings settings;
    private final HunterPlayerView playerView;

    private static final int CELL_BLOCKS = 16;
    private HunterGrid grid;
    private HunterGroundPoint player;
    private double margin;
    private int radius;
    private boolean grounded;
    private boolean gliding;


    public void refreshGrid() {
        grid = runtime.regions().grid();
    }

    void observe(Sensors sensors) {
        player = new HunterGroundPoint(sensors.x() / CELL_BLOCKS, sensors.z() / CELL_BLOCKS);
        margin = HunterTrailCourse.landingRisk(sensors, settings);
        radius = Math.max(1, Math.min(HunterCourseSearch.VIEW_CHUNKS, playerView.viewDistance()));
        grounded = sensors.onGround() && !sensors.gliding();
        gliding = sensors.gliding();
    }

    public HunterGrid grid() {
        return grid;
    }

    public HunterGroundPoint point() {
        return player;
    }

    double blocksTo(BlockPos target) {
        return player == null ? Double.POSITIVE_INFINITY : Math.hypot(player.x() * CELL_BLOCKS - target.getX(), player.z() * CELL_BLOCKS - target.getZ());
    }

    public double landingMargin() {
        return margin;
    }

    public int landingMarginCells() {
        return (int) Math.ceil(margin / HunterPilotCourse.CELL_BLOCKS);
    }

    public int radius() {
        return radius;
    }

    public boolean gliding() {
        return gliding;
    }

    public boolean grounded() {
        return grounded;
    }

    public boolean touchesUnreceived(long cell) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!grid().wasReceived(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz))) return true;
        }
        return false;
    }


    public HunterPilotPosition(HunterRouteRuntime runtime, HunterSettings settings, HunterPlayerView playerView) {
        this.runtime = runtime;
        this.settings = settings;
        this.playerView = playerView;
    }

}
