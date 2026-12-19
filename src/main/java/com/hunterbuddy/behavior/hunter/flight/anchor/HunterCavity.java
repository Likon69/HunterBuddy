package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;

public final class HunterCavity {
    public static final int MAX_HEIGHT = 40;
    private static final int[] DISTANCES = {4, 8, 12, 16, 24, 32};
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private HunterCavity() {}

    public static int freeAbove(WorldReader world, BlockPos feet, int max) {
        int count = 0;
        for (int i = 1; i <= max; i++) {
            BlockPos cell = feet.above(i);
            if (!world.inBounds(cell) || !world.loaded(cell) || !world.state(cell).getCollisionShape(world.client().level, cell).isEmpty()) break;
            count++;
        }
        return count;
    }

    public static int openSkyDistance(WorldReader world, BlockPos feet) {
        return openSkyDistance((dx, dz) -> freeAbove(world, feet.offset(dx, 0, dz), MAX_HEIGHT));
    }

    static int openSkyDistance(IntBinaryOperator freeHeightAt) {
        for (int distance : DISTANCES) {
            for (int[] direction : DIRECTIONS) {
                if (freeHeightAt.applyAsInt(direction[0] * distance, direction[1] * distance) >= MAX_HEIGHT) return distance;
            }
        }
        return -1;
    }
}
