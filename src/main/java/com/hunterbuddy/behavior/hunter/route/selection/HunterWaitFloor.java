package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearPortalExit;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;

final class HunterWaitFloor {
    private HunterWaitFloor() {}

    static boolean safe(WorldReader world, Sensors sensors) {
        if (sensors.inWater() || sensors.submerged() || sensors.inLava() || !sensors.onGround()) return false;
        if (HunterRegearPortalExit.contact(world.feet(), pos -> HunterRegearBox.portalAt(world, pos))) return false;
        BlockPos below = world.feet().down();
        for (BlockPos near : new BlockPos[] {below, below.north(), below.south(), below.east(), below.west()}) {
            if (world.loaded(near) && world.state(near).isOf(Blocks.MAGMA_BLOCK)) return false;
        }
        return !HunterRegearBox.lavaNear(world, world.feet(), 0, 1);
    }
}
