package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;

public final class HunterAnchorSupport {
    private HunterAnchorSupport() {}

    public static boolean solidStand(WorldReader world, BlockPos feet) {
        return solidSupport(world, feet)
            && HunterPortalSite.air(world, feet) && HunterPortalSite.air(world, feet.above()) && HunterPortalSite.air(world, feet.above(2));
    }

    public static boolean solidSupport(WorldReader world, BlockPos feet) {
        return feet != null && world.inBounds(feet.below()) && world.loaded(feet.below())
            && world.state(feet.below()).getFluidState().isEmpty() && world.state(feet.below()).isCollisionShapeFullBlock(world.client().level, feet.below())
            && HunterPortalSite.dry(world, feet);
    }

    static boolean onCell(Sensors sensors, BlockPos floor) {
        return floor != null && sensors.onGround() && HunterDropPhysics.Motion.of(sensors).feet().below().equals(floor);
    }
}
