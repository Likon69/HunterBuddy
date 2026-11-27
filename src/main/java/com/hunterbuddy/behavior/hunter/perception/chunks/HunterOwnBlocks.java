package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterOwnPassages;
import net.minecraft.util.math.BlockPos;

public final class HunterOwnBlocks {
    private final HunterRoute route;
    private final HunterOwnPassages passages = new HunterOwnPassages();

    public HunterOwnBlocks(HunterRoute route) { this.route = route; }

    public boolean contains(HunterSignal signal) {
        HunterDimension current = route.runtime().world().dimension();
        if (current == route.session().dimension() && route.regear().inCurrentDimension()) {
            HunterRegear regear = route.regear();
            if (regear.service().placed() && near(signal, regear.service().pos()) || regear.spare().placed() && near(signal, regear.spare().pos())) return true;
            if (regear.supply().standing() && near(signal, regear.supply().shulker().pos())) return true;
        }
        if (nearFrame(signal, route.crossingRun().skip(), current)) return true;
        return passages.near(current, signal, route.runtime().regions().memory().server(route.runtime().world().server()), route.passageZones().crossings());
    }

    private boolean nearFrame(HunterSignal signal, HunterCheckContext check, HunterDimension dimension) {
        return check != null && (check.returning() && check.journey().returned() ? check.targetDimension() : check.originDimension()) == dimension
            && check.portalState().placed().stream().anyMatch(pos -> near(signal, pos));
    }

    private boolean near(HunterSignal signal, BlockPos pos) {
        return pos != null && pos.getSquaredDistance(new BlockPos(signal.x(), signal.y(), signal.z())) <= 4;
    }
}
