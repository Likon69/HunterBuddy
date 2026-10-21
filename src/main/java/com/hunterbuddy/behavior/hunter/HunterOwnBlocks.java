package com.hunterbuddy.behavior.hunter;

import net.minecraft.util.math.BlockPos;

public final class HunterOwnBlocks {
    private final HunterRoute route;
    private final HunterOwnPassages passages = new HunterOwnPassages();

    HunterOwnBlocks(HunterRoute route) { this.route = route; }

    boolean contains(HunterSignal signal) {
        HunterDimension current = route.runtime.world().dimension();
        if (current == route.dimension() && route.regear.inCurrentDimension()) {
            HunterRegear regear = route.regear;
            if (regear.service.placed && near(signal, regear.service.pos) || regear.spare.placed && near(signal, regear.spare.pos)) return true;
            if (regear.shulkerStanding() && near(signal, regear.shulker.pos())) return true;
        }
        if (nearFrame(signal, route.skip, current)) return true;
        return passages.near(current, signal, route.runtime.regions().memory().server(route.runtime.world().server()), route.crossings);
    }

    private boolean nearFrame(HunterSignal signal, HunterCheckContext check, HunterDimension dimension) {
        return check != null && (check.returning() && check.returned ? check.targetDimension : check.originDimension) == dimension
            && check.placed.stream().anyMatch(pos -> near(signal, pos));
    }

    private boolean near(HunterSignal signal, BlockPos pos) {
        return pos != null && pos.getSquaredDistance(new BlockPos(signal.x(), signal.y(), signal.z())) <= 4;
    }
}
