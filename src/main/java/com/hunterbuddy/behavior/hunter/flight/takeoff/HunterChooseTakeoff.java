package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

final class HunterChooseTakeoff {
    private HunterChooseTakeoff() {}

    static HunterTakeoffMode choose(int attempts, Sensors sensors, FlightPlan plan, Predicate<BlockPos> ownShaft, Predicate<Sensors> ownPlatform, Predicate<BlockPos> inPortal) {
        if (attempts >= HunterTakeoffOwner.MAX_ATTEMPTS) return HunterTakeoffMode.BARITONE;
        if (sensors.inWater() || sensors.submerged()) return HunterTakeoffMode.WATER;
        if (!sensors.onGround() || !plan.world().available()) return HunterTakeoffMode.BARITONE;
        BlockPos feet = plan.world().feet();
        if (plan.attempts().takeoffFailed(feet)) return HunterTakeoffMode.BARITONE;
        return decide(HunterVoidAhead.inOwnShaft(plan.world(), feet, ownShaft) || ownPlatform.test(sensors), !inPortal.test(feet), () -> launchClear(sensors, plan));
    }

    static HunterTakeoffMode decide(boolean ownStructure, boolean outsidePortal, BooleanSupplier launchClear) {
        if (ownStructure) return HunterTakeoffMode.IN_PLACE;
        return outsidePortal && launchClear.getAsBoolean() ? HunterTakeoffMode.IN_PLACE : HunterTakeoffMode.BARITONE;
    }

    private static boolean launchClear(Sensors sensors, FlightPlan plan) {
        return FlightTerrain.launchYaw(new Vec3d(sensors.x(), sensors.y(), sensors.z()), plan.world(), plan.course().destination(), sensors.yaw()).isPresent();
    }
}
