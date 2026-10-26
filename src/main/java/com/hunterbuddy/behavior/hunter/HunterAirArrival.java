package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

final class HunterAirArrival {
    private static final double PASSAGE_BLOCKS = 64;
    private final HunterRoute route;
    private double closest = Double.POSITIVE_INFINITY;
    private double heading = Double.NaN;
    private Reason reason;

    HunterAirArrival(HunterRoute route) { this.route = route; }

    void reset() {
        closest = Double.POSITIVE_INFINITY;
        heading = Double.NaN;
        reason = null;
    }

    double closest() { return closest; }

    boolean reached(BlockPos point, HunterMoveKind kind) {
        if (reason != null) return true;
        double dx = route.player.x() - point.getX();
        double dz = route.player.z() - point.getZ();
        double distance = Math.hypot(dx, dz);
        closest = Math.min(closest, distance);
        if (Double.isNaN(heading)) heading = Math.atan2(-dz, -dx);
        if (distance <= route.settings.decimal("air-arrival-blocks")) reason = Reason.RADIUS;
        else if (passed(dx, dz)) reason = Reason.PASSED;
        if (reason == null) return false;
        route.finishFlightPoint();
        route.runtime.log("MOVE_ARRIVED kind=" + kind + " closest=" + closest + " reason=" + reason.label);
        return true;
    }

    private boolean passed(double dx, double dz) {
        double along = dx * Math.cos(heading) + dz * Math.sin(heading);
        double aside = Math.abs(dz * Math.cos(heading) - dx * Math.sin(heading));
        return along >= 0 && aside <= PASSAGE_BLOCKS;
    }

    private enum Reason {
        RADIUS("radius"), PASSED("passed");

        private final String label;

        Reason(String label) { this.label = label; }
    }
}
