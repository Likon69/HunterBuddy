package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingTargets;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

final class HunterRegearApproach {
    private final HunterRouteRuntime runtime;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final WorldReader world;
    private final HunterBranchRun branch;

    private final HunterDropFlight drop = new HunterDropFlight();
    private final List<BlockPos> airTargets = new ArrayList<>();
    private BlockPos airTarget;

    HunterDropFlight drop() { return drop; }
    BlockPos target() { return airTarget; }

    void clear() {
        drop.clear();
        airTargets.clear();
        airTarget = null;
    }

    void chooseNextTarget(BlockPos here) {
        airTargets.add(here);
        airTarget = new HunterCrossingTargets(this.runtime.regions().grid(), this.session.dimension(), this.navigation.trailChunks(), this.world)
            .shiftTarget(here, airTargets, this.branch.heading(), here.getY());
    }

    HunterRegearApproach(HunterRouteRuntime runtime, HunterRouteSession session, HunterNavigation navigation, WorldReader world,
                         HunterBranchRun branch) {
        this.runtime = runtime;
        this.session = session;
        this.navigation = navigation;
        this.world = world;
        this.branch = branch;
    }

}
