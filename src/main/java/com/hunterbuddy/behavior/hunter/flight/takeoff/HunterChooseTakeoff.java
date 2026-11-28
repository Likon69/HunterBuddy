package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import net.minecraft.util.math.BlockPos;
import java.util.function.Predicate;

final class HunterChooseTakeoff {
    private HunterChooseTakeoff() {}

    static HunterTakeoffMode choose(Sensors sensors, FlightPlan plan, Predicate<BlockPos> ownShaft, Predicate<Sensors> ownPlatform) {
        if (sensors.inWater() || sensors.submerged()) return HunterTakeoffMode.WATER;
        if (!sensors.onGround() || !plan.world().available()) return HunterTakeoffMode.BARITONE;
        BlockPos feet = plan.world().feet();
        if (plan.attempts().takeoffFailed(feet)) return HunterTakeoffMode.BARITONE;
        return decide(HunterVoidAhead.inOwnShaft(plan.world(), feet, ownShaft) || ownPlatform.test(sensors));
    }

    static HunterTakeoffMode decide(boolean ownStructure) { return ownStructure ? HunterTakeoffMode.IN_PLACE : HunterTakeoffMode.BARITONE; }
}
