package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;

public final class HunterAnchorSupport {
    private HunterAnchorSupport() {}

    public static boolean solidStand(WorldReader world, BlockPos feet) {
        return solidSupport(world, feet)
            && HunterPortalSite.air(world, feet) && HunterPortalSite.air(world, feet.up()) && HunterPortalSite.air(world, feet.up(2));
    }

    public static boolean solidSupport(WorldReader world, BlockPos feet) {
        return feet != null && world.inBounds(feet.down()) && world.loaded(feet.down())
            && world.state(feet.down()).getFluidState().isEmpty() && world.state(feet.down()).isFullCube(world.client().world, feet.down())
            && HunterPortalSite.dry(world, feet);
    }

    static boolean onCell(Sensors sensors, BlockPos floor) {
        return floor != null && sensors.onGround() && HunterDropPhysics.Motion.of(sensors).feet().down().equals(floor);
    }
}
