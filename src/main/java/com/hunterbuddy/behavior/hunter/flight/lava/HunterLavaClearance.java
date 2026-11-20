package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterLavaClearance {
    private static final double SAMPLE_STEP = 16;
    private static final int HIGHEST_GOAL_Y = 120;
    private static final int NO_LAVA = Integer.MIN_VALUE;
    private final Function<BlockPos, HunterGroundBelow.Floor> floors;
    private final BooleanSupplier underCeiling;
    private final IntSupplier clearance;

    public HunterLavaClearance(Function<BlockPos, HunterGroundBelow.Floor> floors, BooleanSupplier underCeiling, IntSupplier clearance) {
        this.floors = floors;
        this.underCeiling = underCeiling;
        this.clearance = clearance;
    }

    public int raise(int y, int feetY, List<HunterGroundPoint> path) {
        if (!underCeiling.getAsBoolean()) return y;
        int highestSurface = highestLavaSurface(feetY, path);
        if (highestSurface == NO_LAVA) return y;
        int required = Math.min(HIGHEST_GOAL_Y, highestSurface + clearance.getAsInt());
        return Math.max(y, required);
    }

    public OptionalInt gap(int y, int feetY, List<HunterGroundPoint> path) {
        int highest = highestLavaSurface(feetY, path);
        return highest == NO_LAVA ? OptionalInt.empty() : OptionalInt.of(y - highest);
    }

    private int highestLavaSurface(int feetY, List<HunterGroundPoint> path) {
        int highest = NO_LAVA;
        for (int i = 1; i < path.size(); i++) highest = Math.max(highest, highestOnLeg(feetY, path.get(i - 1), path.get(i)));
        return highest;
    }

    private int highestOnLeg(int feetY, HunterGroundPoint from, HunterGroundPoint to) {
        int highest = NO_LAVA;
        int samples = Math.max(1, (int) Math.ceil(from.distanceTo(to) / SAMPLE_STEP));
        for (int i = 0; i <= samples; i++) {
            double x = from.x() + (to.x() - from.x()) * i / samples;
            double z = from.z() + (to.z() - from.z()) * i / samples;
            highest = Math.max(highest, lavaSurface(new BlockPos((int) Math.floor(x), feetY, (int) Math.floor(z))));
        }
        return highest;
    }

    private int lavaSurface(BlockPos column) {
        HunterGroundBelow.Floor floor = floors.apply(column);
        return floor != null && floor.lava() ? floor.cell().getY() + 1 : NO_LAVA;
    }
}
