package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.BaritoneElytraFollow;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterTrailCourse extends HunterNativeCourse {
    private static final double BARITONE_LANDING_BLOCKS = 48;
    private static final double TARGET_MARGIN_BLOCKS = 16;
    private static final double MIN_TARGET_CHANGE_BLOCKS = 8;

    HunterTrailCourse(HunterRoute route, FlightPlan plan, Supplier<BlockPos> destination) {
        super(plan, route.settings, destination, route.runtime::log, route.flightDistance);
    }

    @Override
    Node flight() { return new BaritoneElytraFollow(DESTINATION, plan.baritone, plan.outputs, this::noteAirborne); }

    @Override
    BlockPos nextTarget(HunterNativeTargetWait wait) { return destination.get(); }

    @Override
    String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        if (!retargets.spaced(ctx.tick())) return null;
        if (ctx.sensors().onGround() && !desired.equals(commanded)) return "TRAIL_RESTART";
        if (deviationFromCommanded(desired) < MIN_TARGET_CHANGE_BLOCKS) return null;
        Sensors sensors = ctx.sensors();
        double speed = Math.hypot(sensors.velocityX(), sensors.velocityZ());
        double landingRisk = BARITONE_LANDING_BLOCKS + TARGET_MARGIN_BLOCKS + speed * settings.integer("native-retarget-min-ticks");
        double distance = distanceToCommanded(sensors);
        if (distance <= landingRisk && deviationFromCommanded(desired) >= MIN_TARGET_CHANGE_BLOCKS)
            return "TRAIL_ADVANCED";
        return super.retargetReason(ctx, desired, heading);
    }
}
