package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandingFloorSearch;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;

final class HunterChooseSetDownFloor extends Action {
    private final FlightPlan plan;
    private final WorldReader world;

    HunterChooseSetDownFloor(FlightPlan plan) {
        super("choose-set-down-floor");
        this.plan = plan;
        this.world = plan.world();
        limit(HunterReusedPortalTree.REACH_TICKS);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        BlockPos floor = HunterLandingFloorSearch.near(world, world.feet());
        if (floor == null) return new Running("no dry floor in reach yet, gliding on");
        plan.course().chooseLanding(floor);
        return Success.INSTANCE;
    }
}
