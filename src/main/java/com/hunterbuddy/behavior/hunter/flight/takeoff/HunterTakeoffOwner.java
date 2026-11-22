package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import java.util.function.Consumer;

public final class HunterTakeoffOwner {
    static final int MAX_ATTEMPTS = 2;
    private static final int BARITONE_PATIENCE_TICKS = 100;
    private final FlightPlan plan;
    private final Consumer<String> log;
    private HunterTakeoffMode mode = HunterTakeoffMode.BARITONE;
    private int attempts;
    private int idleTicks;
    private boolean handoffLogged;

    public HunterTakeoffOwner(FlightPlan plan, Consumer<String> log) {
        this.plan = plan;
        this.log = log;
    }

    public boolean due(Sensors sensors) {
        if (sensors.gliding()) {
            attempts = 0;
            idleTicks = 0;
            handoffLogged = false;
            return false;
        }
        boolean grounded = sensors.onGround() && !sensors.inWater() && !sensors.submerged();
        idleTicks = grounded ? idleTicks + 1 : 0;
        mode = attempts >= MAX_ATTEMPTS ? HunterTakeoffMode.BARITONE
            : HunterChooseTakeoff.choose(sensors, plan, idleTicks >= BARITONE_PATIENCE_TICKS);
        if (mode == HunterTakeoffMode.BARITONE && !handoffLogged) {
            handoffLogged = true;
            log.accept("TAKEOFF_MODE mode=baritone result=handoff");
        }
        return mode != HunterTakeoffMode.BARITONE;
    }

    HunterTakeoffMode mode() { return mode; }

    void noteEnded(boolean gliding, String reason) {
        attempts++;
        idleTicks = 0;
        log.accept("TAKEOFF_MODE mode=" + mode.label() + " result=" + (gliding ? "gliding" : "failed " + reason));
    }
}
