package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import net.minecraft.util.math.BlockPos;

public final class HunterConversionSite {
    private HunterConversionSite() {}

    public static BlockPos of(HunterRegearBox box) {
        return box.known() && box.built() ? box.serviceCell() : null;
    }
}
