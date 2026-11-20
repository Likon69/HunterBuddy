package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import net.minecraft.util.math.BlockPos;

public final class HunterAirArrival {
    private final HunterMovement movement;
    private final HunterBranchRun branch;
    private final HunterPlayerView player;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;

    private static final double PASSAGE_BLOCKS = 64;
    private static final double MAX_TRANSIT_PASSAGE_BLOCKS = 128;
    private double closest = Double.POSITIVE_INFINITY;
    private double heading = Double.NaN;
    private boolean transit;
    private Reason reason;


    public void reset() {
        closest = Double.POSITIVE_INFINITY;
        heading = Double.NaN;
        transit = false;
        reason = null;
    }

    public double closest() { return closest; }

    public boolean reached(BlockPos point, HunterMoveKind kind) {
        if (reason != null) return true;
        transit = kind == HunterMoveKind.TRANSIT;
        double dx = this.player.x() - point.getX();
        double dz = this.player.z() - point.getZ();
        double distance = Math.hypot(dx, dz);
        closest = Math.min(closest, distance);
        if (Double.isNaN(heading)) heading = switch (kind) {
            case TRANSIT -> this.branch.frontier() == null ? this.movement.onwardHeading() : this.branch.frontier().heading();
            case UNSEEN -> this.branch.modernTrail() == null ? this.movement.onwardHeading() : this.branch.modernTrail().unseenHeading();
            default -> Math.atan2(-dz, -dx);
        };
        if (distance <= this.settings.decimal("air-arrival-blocks")) reason = Reason.RADIUS;
        else if (kind != HunterMoveKind.UNSEEN && passed(dx, dz)) reason = Reason.PASSED;
        if (reason == null) return false;
        this.movement.finishFlightPoint();
        this.runtime.log("MOVE_ARRIVED kind=" + kind + " closest=" + closest + " reason=" + reason.label);
        return true;
    }

    private boolean passed(double dx, double dz) {
        double along = dx * Math.cos(heading) + dz * Math.sin(heading);
        double aside = Math.abs(dz * Math.cos(heading) - dx * Math.sin(heading));
        return along >= 0 && aside <= PASSAGE_BLOCKS && (!transit || along <= MAX_TRANSIT_PASSAGE_BLOCKS);
    }

    private enum Reason {
        RADIUS("radius"), PASSED("passed");

        private final String label;

        Reason(String label) { this.label = label; }
    }

    public HunterAirArrival(HunterMovement movement, HunterBranchRun branch, HunterPlayerView player, HunterSettings settings, HunterRouteRuntime runtime) {
        this.movement = movement;
        this.branch = branch;
        this.player = player;
        this.settings = settings;
        this.runtime = runtime;
    }

}
