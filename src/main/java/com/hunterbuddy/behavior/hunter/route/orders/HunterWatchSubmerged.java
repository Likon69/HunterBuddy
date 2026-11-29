package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAlerts;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterWatchSubmerged extends Action {
    static final int STUCK_TICKS = 600;
    private final HunterRoute route;
    private int submerged;
    private boolean reported;

    public HunterWatchSubmerged(HunterRoute route) {
        super("watch-submerged");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        submerged = sensors.submerged() ? submerged + 1 : 0;
        if (submerged >= STUCK_TICKS && !reported) {
            reported = true;
            route.runtime().log("AFLOAT_STUCK seconds=" + submerged / 20 + " air=" + sensors.air() + " health=" + sensors.health());
            HunterAlerts.afloatStuck(route.settings(), route.runState().run());
        }
        return new Running("watching for a long time under the water");
    }
}
