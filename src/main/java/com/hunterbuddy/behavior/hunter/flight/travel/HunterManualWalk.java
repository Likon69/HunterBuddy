package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.Outputs;

public final class HunterManualWalk {
    private static final float TURN_DEGREES = 5;
    private static final float ALIGNED_DEGREES = 30;
    public static final double RUN_DISTANCE = 0.5;
    private static final double PULSE_DISTANCE = 0.2;
    public static final double SNEAK_DISTANCE = 1.0;

    private HunterManualWalk() {}

    public static void toward(Outputs outputs, String owner, Sensors sensors, double dx, double dz) {
        double distance = Math.hypot(dx, dz);
        float yawDiff = yawDifference(sensors, dx, dz);
        turn(outputs, owner, sensors, yawDiff);
        MovementIntent intent = crawlIntent(distance, yawDiff);
        if (intent != null) outputs.movement(owner, intent);
    }

    public static void run(Outputs outputs, String owner, Sensors sensors, double dx, double dz, boolean sneak) {
        float yawDiff = yawDifference(sensors, dx, dz);
        turn(outputs, owner, sensors, yawDiff);
        MovementIntent intent = runIntent(yawDiff, sneak);
        if (intent != null) outputs.movement(owner, intent);
    }

    static MovementIntent crawlIntent(double distance, float yawDiff) {
        if (distance <= PULSE_DISTANCE) return new MovementIntent(false, false, false, false, false, false, false);
        if (Math.abs(yawDiff) >= ALIGNED_DEGREES) return null;
        return new MovementIntent(true, false, false, false, false, distance < SNEAK_DISTANCE, false);
    }

    static MovementIntent runIntent(float yawDiff, boolean sneak) {
        return Math.abs(yawDiff) >= ALIGNED_DEGREES ? null : new MovementIntent(true, false, false, false, false, sneak, false);
    }

    private static float yawDifference(Sensors sensors, double dx, double dz) {
        return Conditions.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - sensors.yaw());
    }

    private static void turn(Outputs outputs, String owner, Sensors sensors, float yawDiff) {
        if (Math.abs(yawDiff) > TURN_DEGREES) {
            outputs.look(owner, new LookIntent(sensors.yaw() + Math.signum(yawDiff) * TURN_DEGREES, sensors.pitch()));
        }
    }
}
