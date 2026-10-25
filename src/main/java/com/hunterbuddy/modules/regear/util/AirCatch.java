package com.hunterbuddy.modules.regear.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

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

    public static BlockPos base(Vec3d position, Vec3d velocity) {
        Vec3d predicted = position;
        if (Math.abs(velocity.y) > MIN_VERTICAL || velocity.horizontalLengthSquared() > MIN_HORIZONTAL_SQUARED) {
            predicted = position.add(velocity.multiply(PREDICTION_TICKS));
        }
        return BlockPos.ofFloored(predicted.getX(), MathHelper.floor(predicted.y) - 1, predicted.getZ());
    }

    public static List<BlockPos> cells(Vec3d position, Vec3d velocity, Vec3d eye, Predicate<BlockPos> replaceable) {
        BlockPos base = base(position, velocity);
        int depth = Math.min(MAX_DEPTH, Math.max(1, (int) Math.ceil(Math.abs(velocity.y) * PREDICTION_TICKS * FALL_DEPTH_FACTOR) + 1));
        List<BlockPos> cells = new ArrayList<>();
        for (int d = 0; d < depth; d++) {
            BlockPos cell = base.down(d);
            if (eye.squaredDistanceTo(Vec3d.ofCenter(cell)) <= REACH * REACH && replaceable.test(cell)) cells.add(cell.toImmutable());
        }
        return cells;
    }

    public static int blocksPerTick(double verticalSpeed) {
        double speed = Math.abs(verticalSpeed);
        if (speed > FAST_FALL) return 3;
        return speed > MEDIUM_FALL ? 2 : 1;
    }

    public static BlockHitResult hit(BlockPos cell, Vec3d eye, Predicate<BlockPos> supporting) {
        BlockHitResult best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction d : Direction.values()) {
            BlockPos against = cell.offset(d);
            if (!supporting.test(against)) continue;
            Direction side = d.getOpposite();
            Vec3d normal = Vec3d.of(side.getVector());
            Vec3d point = Vec3d.ofCenter(against).add(normal.multiply(0.5));
            double distance = eye.squaredDistanceTo(point);
            if (eye.subtract(point).dotProduct(normal) <= 0.0 || distance > REACH * REACH || distance >= bestDistance) continue;
            bestDistance = distance;
            best = new BlockHitResult(point, side, against, false);
        }
        return best != null ? best : PlacementUtils.resolvePlaceHit(cell, REACH);
    }
}
