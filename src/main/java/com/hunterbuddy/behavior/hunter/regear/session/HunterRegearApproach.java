package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingTargets;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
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

    void chooseNextTarget(BlockPos here, HunterDropPhysics.Prediction prediction, int lavaMargin) {
        double fall = prediction.fall();
        BlockPos drift = prediction.cell().subtract(here);
        Predicate<BlockPos> inside = point -> session.area() == null || navigation.areaTargets().regear(point)
            && navigation.areaTargets().platform(point.add(drift));
        airTargets.add(here);
        airTarget = new HunterCrossingTargets(runtime.regions().grid(), session.dimension(), navigation.trailChunks(), world)
            .shiftTarget(here, airTargets, branch.heading(), here.getY(), List.of(
                point -> inside.test(point) && HunterGroundBelow.targetAllowed(world, point) && HunterGroundBelow.targetCuttable(world, point, fall, lavaMargin, true),
                point -> inside.test(point) && HunterGroundBelow.targetCuttable(world, point, fall, lavaMargin, true)));
        if (airTarget == null) airTarget = new HunterCrossingTargets(runtime.regions().grid(), session.dimension(), navigation.trailChunks(), world, true)
            .shiftTarget(here, airTargets, branch.heading(), here.getY(), List.of(inside));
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
