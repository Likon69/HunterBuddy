package com.hunterbuddy.modules.regear.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class AirCatch {
    public static final double REACH = 4.5;
    public static final int PREDICTION_TICKS = 3;
    private static final double FALL_DEPTH_FACTOR = 1.5;
    private static final int MAX_DEPTH = 4;
    private static final double FAST_FALL = 0.45;
    private static final double MEDIUM_FALL = 0.25;
    private static final double MIN_HORIZONTAL_SQUARED = 0.0025;
    private static final double MIN_VERTICAL = 0.05;

    private AirCatch() {}

    public static BlockPos base(Vec3 position, Vec3 velocity) {
        Vec3 predicted = position;
        if (Math.abs(velocity.y) > MIN_VERTICAL || velocity.horizontalDistanceSqr() > MIN_HORIZONTAL_SQUARED) {
            predicted = position.add(velocity.scale(PREDICTION_TICKS));
        }
        return BlockPos.containing(predicted.x(), Mth.floor(predicted.y) - 1, predicted.z());
    }

    public static List<BlockPos> cells(Vec3 position, Vec3 velocity, Vec3 eye, Predicate<BlockPos> replaceable) {
        BlockPos base = base(position, velocity);
        int depth = Math.min(MAX_DEPTH, Math.max(1, (int) Math.ceil(Math.abs(velocity.y) * PREDICTION_TICKS * FALL_DEPTH_FACTOR) + 1));
        List<BlockPos> cells = new ArrayList<>();
        for (int d = 0; d < depth; d++) {
            BlockPos cell = base.below(d);
            if (eye.distanceToSqr(Vec3.atCenterOf(cell)) <= REACH * REACH && replaceable.test(cell)) cells.add(cell.immutable());
        }
        return cells;
    }

    public static int blocksPerTick(double verticalSpeed) {
        double speed = Math.abs(verticalSpeed);
        if (speed > FAST_FALL) return 3;
        return speed > MEDIUM_FALL ? 2 : 1;
    }

    public static BlockHitResult hit(BlockPos cell, Vec3 eye, Predicate<BlockPos> supporting) {
        BlockHitResult best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction d : Direction.values()) {
            BlockPos against = cell.relative(d);
            if (!supporting.test(against)) continue;
            Direction side = d.getOpposite();
            Vec3 normal = Vec3.atLowerCornerOf(side.getUnitVec3i());
            Vec3 point = Vec3.atCenterOf(against).add(normal.scale(0.5));
            double distance = eye.distanceToSqr(point);
            if (eye.subtract(point).dot(normal) <= 0.0 || distance > REACH * REACH || distance >= bestDistance) continue;
            bestDistance = distance;
            best = new BlockHitResult(point, side, against, false);
        }
        return best != null ? best : PlacementUtils.resolvePlaceHit(cell, REACH);
    }
}
