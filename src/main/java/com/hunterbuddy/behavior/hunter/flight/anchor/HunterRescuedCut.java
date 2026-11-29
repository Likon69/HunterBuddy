package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterRedeployReserve;
import java.util.OptionalDouble;

public final class HunterRescuedCut {
    public static final int MAX_RESCUES = 2;
    public static final double STABLE_SINK = 0.5;
    public static final double NORMAL_DROP_DEPTH = 18;

    private HunterRescuedCut() {}

    public static boolean allowed(int rescues, Sensors sensors, OptionalDouble ground) {
        if (rescues == 0) return true;
        return rescues < MAX_RESCUES && sensors.gliding() && sensors.velocityY() >= -STABLE_SINK
            && ground.isPresent() && ground.getAsDouble() > HunterRedeployReserve.blocks(sensors.velocityY());
    }

    public static double safeHeight() { return HunterRedeployReserve.blocks(-STABLE_SINK); }
}
