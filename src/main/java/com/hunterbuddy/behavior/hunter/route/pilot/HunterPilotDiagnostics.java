package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import java.util.HashMap;
import java.util.Map;

final class HunterPilotDiagnostics {
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;

    private static final long INTERVAL_TICKS = 20;
    private final Map<String, String> states = new HashMap<>();
    private final Map<String, Long> loggedAt = new HashMap<>();


    void note(String label, String state, String detail) {
        if (state.equals(states.get(label)) && runState.clockTick() - loggedAt.get(label) < INTERVAL_TICKS) return;
        states.put(label, state);
        loggedAt.put(label, runState.clockTick());
        runtime.log(label + " tick=" + runState.clockTick() + " " + detail);
    }

    HunterPilotDiagnostics(HunterRunState runState, HunterRouteRuntime runtime) {
        this.runState = runState;
        this.runtime = runtime;
    }

}
