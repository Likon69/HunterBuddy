package com.hunterbuddy.behavior.hunter.flight.anchor;

import net.minecraft.util.math.BlockPos;

final class HunterApproachDirection {
    private double x;
    private double z;
    private boolean aimed;
    private boolean refined;
    private BlockPos fixedFor;

    double x() { return x; }

    double z() { return z; }

    boolean aimed() { return aimed; }

    boolean refined() { return refined; }

    void fix(BlockPos point, double fromX, double fromZ, double velocityX, double velocityZ, boolean refinedNow) {
        double distance = Math.hypot(point.getX() + 0.5 - fromX, point.getZ() + 0.5 - fromZ);
        double speed = Math.hypot(velocityX, velocityZ);
        x = distance > 0 ? (point.getX() + 0.5 - fromX) / distance : speed > 0 ? velocityX / speed : 1;
        z = distance > 0 ? (point.getZ() + 0.5 - fromZ) / distance : speed > 0 ? velocityZ / speed : 0;
        refined = refinedNow;
        aimed = true;
        fixedFor = point;
    }

    boolean fixedForAnotherColumn(BlockPos point) {
        return aimed && fixedFor != null && (fixedFor.getX() != point.getX() || fixedFor.getZ() != point.getZ());
    }

    boolean usableFor(BlockPos point) { return aimed && !fixedForAnotherColumn(point); }

    static boolean due(boolean aimed, boolean refined, boolean near, boolean passed) { return !aimed || !refined && near && !passed; }

    void reset(BlockPos target) {
        if (target != null && target.equals(fixedFor)) return;
        forget();
    }

    void forget() {
        aimed = false;
        refined = false;
    }
}
