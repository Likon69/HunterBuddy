package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

final class HunterAirArrival {
    private static final double PASSAGE_BLOCKS = 128;
    private static final double DEPARTURE_BLOCKS = 16;
    private final HunterRoute route;
    private double closest = Double.POSITIVE_INFINITY;
    private Reason reason;

    HunterAirArrival(HunterRoute route) { this.route = route; }

    void reset() {
        closest = Double.POSITIVE_INFINITY;
        reason = null;
    }

    double closest() { return closest; }

    boolean reached(BlockPos point, HunterMoveKind kind) {
        if (reason != null) return true;
        double distance = Math.hypot(route.player.x() - point.getX(), route.player.z() - point.getZ());
        closest = Math.min(closest, distance);
        if (distance <= route.settings.decimal("air-arrival-blocks")) reason = Reason.RADIUS;
        else if (closest <= PASSAGE_BLOCKS && distance > closest + DEPARTURE_BLOCKS) reason = Reason.PASSED;
        if (reason == null) return false;
        route.finishFlightPoint();
        route.runtime.log("MOVE_ARRIVED kind=" + kind + " closest=" + closest + " reason=" + reason.label);
        return true;
    }

    private enum Reason {
        RADIUS("radius"), PASSED("passed");

        private final String label;

        Reason(String label) { this.label = label; }
    }
}
