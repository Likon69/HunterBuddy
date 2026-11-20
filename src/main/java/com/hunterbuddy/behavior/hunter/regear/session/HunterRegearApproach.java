package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingTargets;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

final class HunterRegearApproach {
    private final HunterRoute route;
    private final HunterDropFlight drop = new HunterDropFlight();
    private final List<BlockPos> airTargets = new ArrayList<>();
    private BlockPos airTarget;

    HunterRegearApproach(HunterRoute route) { this.route = route; }
    HunterDropFlight drop() { return drop; }
    BlockPos target() { return airTarget; }

    void clear() {
        drop.clear();
        airTargets.clear();
        airTarget = null;
    }

    void chooseNextTarget(BlockPos here) {
        airTargets.add(here);
        airTarget = new HunterCrossingTargets(route.runtime().regions().grid(), route.session().dimension(), route.navigation().trailChunks(), route.world())
            .shiftTarget(here, airTargets, route.branch().heading(), here.getY());
    }
}
