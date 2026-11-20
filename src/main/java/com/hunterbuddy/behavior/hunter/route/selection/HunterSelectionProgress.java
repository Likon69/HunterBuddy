package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterSelectionProgress {
    private final HunterRoute route;
    private String branch;
    private long since;
    private double x;
    private double z;
    private boolean relaunched;
    private long lastSeen = Long.MIN_VALUE;

    HunterSelectionProgress(HunterRoute route) { this.route = route; }

    boolean relaunched() { return relaunched; }

    boolean stalled(Sensors sensors) {
        if (!route.selection().accessing() && !route.selection().following()) return false;
        String id = route.selection().plan().current().id();
        if (route.runState().clockTick() - lastSeen > 1) restart(sensors);
        lastSeen = route.runState().clockTick();
        if (route.selection().waiting()) { restart(sensors); return false; }
        double moved = Math.hypot(sensors.x() - x, sensors.z() - z);
        if (!id.equals(branch)) { branch = id; relaunched = false; restart(sensors); }
        else if (moved > route.settings().integer("stalled-move-blocks")) restart(sensors);
        return route.runState().clockTick() - since >= route.settings().integer("stalled-wait-ticks");
    }

    int stalledTicks() { return (int) (route.runState().clockTick() - since); }

    void relaunch(Sensors sensors) { relaunched = true; restart(sensors); }

    private void restart(Sensors sensors) { since = route.runState().clockTick(); x = sensors.x(); z = sensors.z(); }
}
