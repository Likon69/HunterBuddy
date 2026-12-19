package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

final class HunterLavaShore {
    private static final int LOWEST_OFFSET = -1;
    private static final int HIGHEST_OFFSET = 2;

    private HunterLavaShore() {}

    static BlockPos nearestStand(WorldReader world, BlockPos feet, int reach, int budget) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        int inspected = 0;
        for (int ring = 0; ring <= reach; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    for (int dy = LOWEST_OFFSET; dy <= HIGHEST_OFFSET; dy++) {
                        if (++inspected > budget) return best;
                        BlockPos cell = feet.offset(dx, dy, dz);
                        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (distance < bestDistance && standable(world, cell)) {
                            best = cell;
                            bestDistance = distance;
                        }
                    }
                }
            }
        }
        return best;
    }

    static boolean standable(WorldReader world, BlockPos feet) {
        BlockPos floor = feet.below();
        return world.inBounds(floor) && world.loaded(floor) && world.state(floor).getFluidState().isEmpty()
            && world.state(floor).isCollisionShapeFullBlock(world.client().level, floor)
            && HunterPortalSite.air(world, feet) && HunterPortalSite.air(world, feet.above()) && !lavaAround(world, feet);
    }

    private static boolean lavaAround(WorldReader world, BlockPos feet) {
        if (HunterLavaTerrain.lava(world, feet.above(2))) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (HunterLavaTerrain.lava(world, feet.relative(direction)) || HunterLavaTerrain.lava(world, feet.above().relative(direction))) return true;
        }
        return false;
    }
}
