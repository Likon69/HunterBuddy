package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

final class HunterChooseTakeoff {
    private static final float SECTOR_DEGREES = 11.25f;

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

    static boolean towardDestination(Optional<Float> launchYaw, float desiredYaw) {
        return launchYaw.filter(yaw -> Math.abs(Conditions.wrap(yaw - desiredYaw)) <= SECTOR_DEGREES).isPresent();
    }

    private static boolean launchClear(Sensors sensors, FlightPlan plan) {
        Vec3d feet = new Vec3d(sensors.x(), sensors.y(), sensors.z());
        BlockPos destination = plan.course().destination();
        return towardDestination(FlightTerrain.launchYaw(feet, plan.world(), destination, sensors.yaw()), FlightTerrain.desiredYaw(feet, destination, sensors.yaw()));
    }
}
