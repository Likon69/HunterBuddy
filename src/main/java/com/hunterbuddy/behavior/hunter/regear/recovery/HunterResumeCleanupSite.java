package com.hunterbuddy.behavior.hunter.regear.recovery;

import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterResumeCleanupSite {
    static final int MAX_DISTANCE_SQUARED = 16;
    private static final int LAVA_FROM = -1;
    private static final int LAVA_TO = 2;

    private HunterResumeCleanupSite() {}

    public static String blocked(HunterRoute route) {
        HunterRegear regear = route.regear();
        BlockPos feet = route.world().feet();
        List<BlockPos> stored = new ArrayList<>();
        if (regear.supply().standing() && regear.supply().shulker().pos() != null) stored.add(regear.supply().shulker().pos());
        if (regear.service().placed() && regear.service().pos() != null) stored.add(regear.service().pos());
        if (regear.spare().placed() && regear.spare().pos() != null) stored.add(regear.spare().pos());
        return reason(stored, feet, pos -> route.world().loaded(pos),
            pos -> HunterRegearBox.lavaNear(route.world(), pos, LAVA_FROM, LAVA_TO), HunterRegearBox.floorFilled(route.world(), feet.down()));
    }

    static String reason(List<BlockPos> stored, BlockPos feet, java.util.function.Predicate<BlockPos> loaded, java.util.function.Predicate<BlockPos> lavaNear, boolean floorUnderFeet) {
        if (!floorUnderFeet) return "void";
        if (lavaNear.test(feet)) return "lava";
        for (BlockPos pos : stored) {
            if (!loaded.test(pos)) return "unloaded";
            if (pos.getSquaredDistance(feet) > MAX_DISTANCE_SQUARED) return "far";
            if (lavaNear.test(pos)) return "lava";
        }
        return null;
    }
}
