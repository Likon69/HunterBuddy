package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import java.util.Optional;
import java.util.function.Predicate;

final class HunterChooseTakeoff {
    private HunterChooseTakeoff() {}

    static HunterTakeoffMode choose(Sensors sensors, FlightPlan plan, Predicate<BlockPos> ownShaft) {
        if (sensors.inWater() || sensors.submerged()) return HunterTakeoffMode.WATER;
        if (!sensors.onGround() || !plan.world().available()) return HunterTakeoffMode.BARITONE;
        BlockPos feet = plan.world().feet();
        if (plan.attempts().takeoffFailed(feet)) return HunterTakeoffMode.BARITONE;
        Optional<Float> yaw = FlightTerrain.launchYaw(new Vec3d(sensors.x(), sensors.y(), sensors.z()), plan.world(),
            plan.course().destination(), sensors.yaw());
        if (yaw.isEmpty()) return HunterTakeoffMode.BARITONE;
        return decide(HunterVoidAhead.at(plan.world(), feet, yaw.get()), HunterVoidAhead.inOwnShaft(plan.world(), feet, ownShaft));
    }

    static HunterTakeoffMode decide(boolean voidAhead, boolean ownShaftNearby) { return voidAhead || ownShaftNearby ? HunterTakeoffMode.IN_PLACE : HunterTakeoffMode.BARITONE; }
}
