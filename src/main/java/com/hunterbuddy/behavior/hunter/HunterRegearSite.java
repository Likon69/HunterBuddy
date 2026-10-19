package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.FlightTerrain;
import com.hunterbuddy.behavior.mc.WorldReader;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public record HunterRegearSite(BlockPos service, BlockPos shulker) {
    public static HunterRegearSite find(WorldReader world) {
        if (world.client().player.isGliding() || !world.client().player.isOnGround()) return null;
        return find(world, world.feet());
    }

    static HunterRegearSite find(WorldReader world, BlockPos feet) {
        if (!FlightTerrain.landing(feet, world) || !HunterPortalSite.dry(world, feet)) return null;
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos service = feet.offset(direction);
            BlockPos shulker = feet.offset(direction.getOpposite());
            if (usable(world, service) && usable(world, shulker)) return new HunterRegearSite(service.toImmutable(), shulker.toImmutable());
        }
        return null;
    }

    private static boolean usable(WorldReader world, BlockPos cell) {
        return HunterPortalSite.air(world, cell) && HunterPortalSite.air(world, cell.up())
            && HunterPortalSite.solid(world, cell.down()) && HunterPortalSite.dry(world, cell);
    }
}
