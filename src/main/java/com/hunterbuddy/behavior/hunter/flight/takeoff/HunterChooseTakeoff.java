package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

final class HunterChooseTakeoff {
    private static final float SECTOR_DEGREES = 11.25f;

    private HunterChooseTakeoff() {}

    static HunterTakeoffMode choose(int attempts, Sensors sensors, FlightPlan plan, Predicate<BlockPos> ownShaft, Predicate<Sensors> ownPlatform) {
        if (attempts >= HunterTakeoffOwner.MAX_ATTEMPTS) return HunterTakeoffMode.BARITONE;
        if (sensors.inWater() || sensors.submerged()) return HunterTakeoffMode.WATER;
        if (!sensors.onGround() || !plan.world().available()) return HunterTakeoffMode.BARITONE;
        BlockPos feet = plan.world().feet();
        if (plan.attempts().takeoffFailed(feet)) return HunterTakeoffMode.BARITONE;
        return decide(HunterVoidAhead.inOwnShaft(plan.world(), feet, ownShaft) || ownPlatform.test(sensors));
    }

    static HunterTakeoffMode decide(boolean ownStructure) {
        return ownStructure ? HunterTakeoffMode.IN_PLACE : HunterTakeoffMode.BARITONE;
    }

    static boolean towardDestination(Optional<Float> launchYaw, float desiredYaw) {
        return launchYaw.filter(yaw -> Math.abs(Conditions.wrap(yaw - desiredYaw)) <= SECTOR_DEGREES).isPresent();
    }
}
