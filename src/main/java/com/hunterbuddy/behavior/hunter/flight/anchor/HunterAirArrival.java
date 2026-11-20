package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterAirArrival {
    private static final double PASSAGE_BLOCKS = 64;
    private static final double MAX_TRANSIT_PASSAGE_BLOCKS = 128;
    private final HunterRoute route;
    private double closest = Double.POSITIVE_INFINITY;
    private double heading = Double.NaN;
    private boolean transit;
    private Reason reason;

    public HunterAirArrival(HunterRoute route) { this.route = route; }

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
        double dx = route.player().x() - point.getX();
        double dz = route.player().z() - point.getZ();
        double distance = Math.hypot(dx, dz);
        closest = Math.min(closest, distance);
        if (Double.isNaN(heading)) heading = switch (kind) {
            case TRANSIT -> route.branch().frontier() == null ? route.movement().onwardHeading() : route.branch().frontier().heading();
            case UNSEEN -> route.branch().modernTrail() == null ? route.movement().onwardHeading() : route.branch().modernTrail().unseenHeading();
            default -> Math.atan2(-dz, -dx);
        };
        if (distance <= route.settings().decimal("air-arrival-blocks")) reason = Reason.RADIUS;
        else if (kind != HunterMoveKind.UNSEEN && passed(dx, dz)) reason = Reason.PASSED;
        if (reason == null) return false;
        route.movement().finishFlightPoint();
        route.runtime().log("MOVE_ARRIVED kind=" + kind + " closest=" + closest + " reason=" + reason.label);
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
}
