package com.hunterbuddy.modules.flowesp;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;

interface ScanRules {
    int minY();

    int maxY();

    boolean counts(FluidState fluid);

    boolean isRoof(int y, FluidState fluid);

    boolean filtersLakes();

    static boolean isLava(FluidState fluid) {
        return fluid.is(FluidTags.LAVA);
    }

    static boolean isWater(FluidState fluid) {
        return fluid.is(FluidTags.WATER);
    }
}
