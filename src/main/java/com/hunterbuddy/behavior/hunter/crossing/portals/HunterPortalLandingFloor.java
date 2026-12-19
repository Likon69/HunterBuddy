package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class HunterPortalLandingFloor {
    private HunterPortalLandingFloor() {}

    public static boolean allowed(WorldReader world, BlockPos point) { return refusal(world, point) == null; }

    public static String refusal(WorldReader world, BlockPos point) {
        if (point == null || !world.inBounds(point) || !world.loaded(point)) return "not-loaded";
        int reach = world.state(point).is(Blocks.NETHER_PORTAL) ? 0 : 1;
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
            for (int y = -1; y <= 2; y++) {
                BlockPos pos = point.offset(x, y, z);
                if (!world.inBounds(pos) || !world.loaded(pos)) return "not-loaded";
            }
        }
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
            for (int y = 0; y <= 2; y++) {
                var state = world.state(point.offset(x, y, z));
                if (!state.isAir() && !state.is(Blocks.NETHER_PORTAL)) return "not-free";
            }
        }
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
            BlockPos floor = point.offset(x, -1, z);
            if (!world.state(floor).isCollisionShapeFullBlock(world.client().level, floor)) return "no-floor";
        }
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
            BlockPos floor = point.offset(x, -1, z);
            if (!world.state(floor).getFluidState().isEmpty() || world.state(floor).is(Blocks.MAGMA_BLOCK)) return "not-dry";
        }
        return HunterPortalSite.dry(world, point) ? null : "not-dry";
    }
}
