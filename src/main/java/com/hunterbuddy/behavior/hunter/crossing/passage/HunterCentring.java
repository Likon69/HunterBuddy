package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.resource.MovementIntent;

final class HunterCentring {
    private static final double PLAYER_WIDTH_BLOCKS = 0.6;
    static final double TOLERANCE = (1 - PLAYER_WIDTH_BLOCKS) / 2;

    record Offset(double dx, double dz) {
        boolean off() { return Math.abs(dx) > TOLERANCE || Math.abs(dz) > TOLERANCE; }
    }

    private HunterCentring() {}

    static Offset offset(double x, double z) { return new Offset(Math.floor(x) + 0.5 - x, Math.floor(z) + 0.5 - z); }

    static MovementIntent toward(Offset offset, double yawDegrees, boolean jump) {
        double yaw = Math.toRadians(yawDegrees);
        double forward = offset.dx() * -Math.sin(yaw) + offset.dz() * Math.cos(yaw);
        double right = offset.dx() * -Math.cos(yaw) + offset.dz() * -Math.sin(yaw);
        boolean off = offset.off();
        return new MovementIntent(off && forward > TOLERANCE / 2, off && forward < -TOLERANCE / 2, off && right < -TOLERANCE / 2, off && right > TOLERANCE / 2, jump, false, false);
    }
}
