package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterSecondGate;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import java.util.function.LongSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterAirArrival {
    private final HunterMovement movement;
    private final HunterBranchRun branch;
    private final HunterPlayerView player;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;
    private final HunterSecondGate second;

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
        double dx = player.x() - point.getX();
        double dz = player.z() - point.getZ();
        double distance = Math.hypot(dx, dz);
        closest = Math.min(closest, distance);
        if (Double.isNaN(heading)) heading = chosenHeading(point, kind, dx, dz);
        if (distance <= settings.decimal("air-arrival-blocks")) reason = Reason.RADIUS;
        else if (kind != HunterMoveKind.UNSEEN && passed(dx, dz)) reason = Reason.PASSED;
        if (reason == null) {
            if (second.open()) runtime.log("MOVE_PASSAGE kind=" + kind + " heading=" + tenth(Math.toDegrees(heading)) + " along=" + tenth(along(dx, dz))
                + " aside=" + tenth(aside(dx, dz)) + " distance=" + tenth(distance) + " closest=" + tenth(closest));
            return false;
        }
        movement.finishFlightPoint();
        runtime.log("MOVE_ARRIVED kind=" + kind + " closest=" + closest + " reason=" + reason.label);
        return true;
    }

    private double chosenHeading(BlockPos point, HunterMoveKind kind, double dx, double dz) {
        return switch (kind) {
            case TRANSIT -> branch.frontier() == null ? movement.headingToward(point) : branch.frontier().heading();
            case UNSEEN -> branch.modernTrail() == null ? movement.onwardHeading() : branch.modernTrail().unseenHeading();
            default -> Math.atan2(-dz, -dx);
        };
    }

    private boolean passed(double dx, double dz) {
        double along = along(dx, dz);
        return along >= 0 && aside(dx, dz) <= PASSAGE_BLOCKS && (!transit || along <= MAX_TRANSIT_PASSAGE_BLOCKS);
    }

    private double along(double dx, double dz) { return dx * Math.cos(heading) + dz * Math.sin(heading); }

    private double aside(double dx, double dz) { return Math.abs(dz * Math.cos(heading) - dx * Math.sin(heading)); }

    private static double tenth(double value) { return Math.round(value * 10) / 10.0; }

    private enum Reason {
        RADIUS("radius"), PASSED("passed");

        private final String label;

        Reason(String label) { this.label = label; }
    }

    public HunterAirArrival(HunterMovement movement, HunterBranchRun branch, HunterPlayerView player, HunterSettings settings, HunterRouteRuntime runtime, LongSupplier clock) {
        this.movement = movement;
        this.branch = branch;
        this.player = player;
        this.settings = settings;
        this.runtime = runtime;
        second = new HunterSecondGate(clock);
    }

}
