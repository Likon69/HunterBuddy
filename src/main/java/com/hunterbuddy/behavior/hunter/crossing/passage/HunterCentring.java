package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.resource.MovementIntent;

public final class HunterCentring {
    static final double PLAYER_WIDTH_BLOCKS = 0.6;
    public static final double TOLERANCE = (1 - PLAYER_WIDTH_BLOCKS) / 2;

    public record Offset(double dx, double dz) {
        public boolean off() { return Math.abs(dx) > TOLERANCE || Math.abs(dz) > TOLERANCE; }
    }

    private HunterCentring() {}

    public static Offset offset(double x, double z) { return new Offset(Math.floor(x) + 0.5 - x, Math.floor(z) + 0.5 - z); }

    public static MovementIntent toward(Offset offset, double yawDegrees, boolean jump) {
        double yaw = Math.toRadians(yawDegrees);
        double forward = offset.dx() * -Math.sin(yaw) + offset.dz() * Math.cos(yaw);
        double right = offset.dx() * -Math.cos(yaw) + offset.dz() * -Math.sin(yaw);
        boolean off = offset.off();
        return new MovementIntent(off && forward > TOLERANCE / 2, off && forward < -TOLERANCE / 2, off && right < -TOLERANCE / 2, off && right > TOLERANCE / 2, jump, false, false);
    }
}
