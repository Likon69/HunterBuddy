package com.hunterbuddy.behavior.hunter;

import java.util.HashMap;
import java.util.Map;

final class HunterPilotDiagnostics {
    private static final long INTERVAL_TICKS = 20;
    private final HunterRoute route;
    private final Map<String, String> states = new HashMap<>();
    private final Map<String, Long> loggedAt = new HashMap<>();

    HunterPilotDiagnostics(HunterRoute route) { this.route = route; }

    void note(String label, String state, String detail) {
        if (state.equals(states.get(label)) && route.clockTick - loggedAt.get(label) < INTERVAL_TICKS) return;
        states.put(label, state);
        loggedAt.put(label, route.clockTick);
        route.runtime.log(label + " tick=" + route.clockTick + " " + detail);
    }
}
