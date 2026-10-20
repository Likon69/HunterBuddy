package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.Conditions;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.Outputs;

final class HunterManualWalk {
    private static final float TURN_DEGREES = 5;
    private static final float ALIGNED_DEGREES = 30;
    private static final double RUN_DISTANCE = 0.5;
    private static final double PULSE_DISTANCE = 0.2;
    private static final double SNEAK_DISTANCE = 1.0;

    private HunterManualWalk() {}

    static void toward(Outputs outputs, String owner, Sensors sensors, double dx, double dz, int tick) {
        double distance = Math.hypot(dx, dz);
        float yawDiff = Conditions.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - sensors.yaw());
        if (Math.abs(yawDiff) > TURN_DEGREES) {
            outputs.look(owner, new LookIntent(sensors.yaw() + Math.signum(yawDiff) * TURN_DEGREES, sensors.pitch()));
        }
        if (Math.abs(yawDiff) >= ALIGNED_DEGREES) return;
        boolean forward = distance > RUN_DISTANCE || distance > PULSE_DISTANCE && tick % 3 == 0;
        outputs.movement(owner, new MovementIntent(forward, false, false, false, false, distance < SNEAK_DISTANCE, false));
    }
}
