package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.lava.HunterFallCatch;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.OptionalDouble;

public final class HunterAirborneDanger {
    private HunterAirborneDanger() {}

    public static boolean unsupported(Sensors sensors) {
        return !sensors.onGround() && !sensors.inWater() && !sensors.submerged() && !sensors.inLava() && !sensors.climbing();
    }

    public static boolean fallingWithoutGlide(Sensors sensors, OptionalDouble groundDistance) {
        return unsupported(sensors) && !sensors.gliding() && (groundDistance.isEmpty() || groundDistance.getAsDouble() > HunterFallCatch.SAFE_FALL_DISTANCE);
    }

    public static OptionalDouble groundDistance(WorldReader world, Sensors sensors) {
        HunterGroundBelow.Floor floor = HunterGroundBelow.scan(world, world.feet());
        return floor == null ? OptionalDouble.empty() : OptionalDouble.of(sensors.y() - floor.cell().getY() - 1);
    }
}
