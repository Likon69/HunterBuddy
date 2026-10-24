package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.modules.regear.util.PlacementUtils;
import java.util.OptionalDouble;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

final class HunterFallCatch {
    static final double SAFE_FALL_DISTANCE = 3.0;
    private static final double NEAR_SPEED = 1.0;
    private static final double MIN_TICKS_SPEED = 0.1;
    private static final int NEAR_DEPTH = 1;
    private static final int FAR_DEPTH = 2;
    private static final int MAX_DRIFT_CELLS = 1;

    private HunterFallCatch() {}

    static boolean fastFallOverLava(double velocityY, OptionalDouble lavaGap, double minSpeed, double minGap) {
        return velocityY < -minSpeed && lavaGap.isPresent() && lavaGap.getAsDouble() > minGap;
    }

    static boolean glidingTowardLava(double velocityY, OptionalDouble lavaGap, double minGap) {
        return velocityY < 0 && lavaGap.isPresent() && lavaGap.getAsDouble() < minGap;
    }

    static boolean glideClearOfLava(double velocityY, OptionalDouble lavaGap, double minGap) {
        return velocityY >= 0 && (lavaGap.isEmpty() || lavaGap.getAsDouble() >= minGap);
    }

    static BlockPos catchCell(HunterDropPhysics.Motion motion) {
        double speed = Math.abs(motion.vy());
        int depth = speed < NEAR_SPEED ? NEAR_DEPTH : FAR_DEPTH;
        double ticks = depth / Math.max(MIN_TICKS_SPEED, speed);
        int dx = MathHelper.clamp((int) Math.round(motion.vx() * ticks), -MAX_DRIFT_CELLS, MAX_DRIFT_CELLS);
        int dz = MathHelper.clamp((int) Math.round(motion.vz() * ticks), -MAX_DRIFT_CELLS, MAX_DRIFT_CELLS);
        return motion.feet().add(dx, -depth, dz);
    }

    static boolean withinReach(Vec3d eye, BlockPos cell) {
        return eye.squaredDistanceTo(Vec3d.ofCenter(cell)) <= PlacementUtils.DEFAULT_REACH * PlacementUtils.DEFAULT_REACH;
    }

    static double landingDamage(double fallDistance, double remainingFall) {
        return fallDistance + remainingFall - SAFE_FALL_DISTANCE;
    }

    static boolean cushionWanted(boolean fireResistant, double landingDamage, double health, int healthMargin) {
        return fireResistant && landingDamage >= health - healthMargin;
    }
}
