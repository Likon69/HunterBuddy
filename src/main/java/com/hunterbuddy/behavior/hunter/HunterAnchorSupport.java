package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.WorldReader;
import net.minecraft.util.math.BlockPos;

final class HunterAnchorSupport {
    private HunterAnchorSupport() {}

    static boolean solidStand(WorldReader world, BlockPos feet) {
        return solidSupport(world, feet)
            && HunterPortalSite.air(world, feet) && HunterPortalSite.air(world, feet.up()) && HunterPortalSite.air(world, feet.up(2));
    }

    static boolean solidSupport(WorldReader world, BlockPos feet) {
        return feet != null && world.inBounds(feet.down()) && world.loaded(feet.down())
            && world.state(feet.down()).getFluidState().isEmpty() && world.state(feet.down()).isFullCube(world.client().world, feet.down())
            && HunterPortalSite.dry(world, feet);
    }

    static boolean onCell(Sensors sensors, BlockPos floor) {
        return floor != null && sensors.onGround() && HunterDropPhysics.Motion.of(sensors).feet().down().equals(floor);
    }
}
