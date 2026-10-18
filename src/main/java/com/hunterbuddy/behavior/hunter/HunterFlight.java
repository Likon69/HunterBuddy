package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.trees.FlyToTree;
import net.minecraft.util.math.BlockPos;

public final class HunterFlight extends Composite {
    public HunterFlight(HunterRoute route, FlightPlan plan, HunterRouteBrain brain) {
        super("hunter-observed-continuous-flight", brain, HunterTravel.nativeMode(route)
            ? new HunterNativeTravel(plan, route.settings, () -> projected(route, plan), route.runtime::log, route.flightDistance) : FlyToTree.build(plan));
        plan.cruiseThrough = !plan.returning;
        plan.observer = ctx -> route.observe(ctx, plan, brain);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) { return children().get(1).execute(ctx); }

    private static BlockPos projected(HunterRoute route, FlightPlan plan) {
        if (plan.returning) return plan.home;
        double ahead = route.settings.decimal("native-path-distance");
        double heading = route.phase == HunterRoute.Phase.FOLLOW || route.phase == HunterRoute.Phase.GAP ? route.heading
            : Math.atan2(plan.destination.getZ() - route.world.client().player.getZ(), plan.destination.getX() - route.world.client().player.getX());
        return new BlockPos((int) Math.floor(route.world.client().player.getX() + Math.cos(heading) * ahead),
            Math.clamp(route.world.feet().getY(), 16, 120), (int) Math.floor(route.world.client().player.getZ() + Math.sin(heading) * ahead));
    }
}
