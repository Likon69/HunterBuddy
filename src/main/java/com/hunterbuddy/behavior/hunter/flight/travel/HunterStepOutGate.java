package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterStepOut;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import java.util.function.Consumer;

final class HunterStepOutGate {
    private final FlightPlan plan;
    private final Consumer<String> log;
    private boolean heldNoted;

    HunterStepOutGate(FlightPlan plan, Consumer<String> log) {
        this.plan = plan;
        this.log = log;
    }

    static boolean due(boolean groundedInFrame, boolean elytraDestinationSet) { return groundedInFrame && !elytraDestinationSet; }

    boolean due(Sensors sensors) {
        if (!HunterStepOut.groundedInFrame(sensors, plan.world(), plan.outputs())) {
            heldNoted = false;
            return false;
        }
        if (due(true, sensors.elytraDestinationSet())) return true;
        if (!heldNoted) {
            heldNoted = true;
            log.accept("TAKEOFF_STEP_OUT_SKIPPED reason=baritone-walking-to-takeoff");
        }
        return false;
    }
}
