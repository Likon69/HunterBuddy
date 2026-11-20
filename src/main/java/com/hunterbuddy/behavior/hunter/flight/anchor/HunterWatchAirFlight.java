package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterWatchAirFlight extends Action {
    private final HunterRoute route;
    private boolean owned;
    private boolean glided;

    public HunterWatchAirFlight(HunterRoute route) {
        super("watch-air-flight-control");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    public boolean stopped() { return owned && !route.outputs().ownElytra(); }
    public boolean glided() { return glided; }

    public void handOff() { owned = false; }

    @Override
    protected void onActionStart(TickContext ctx) { owned = false; glided = false; }

    @Override
    protected void onReset() { owned = false; glided = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            owned |= route.outputs().ownElytra();
            glided |= ctx.sensors().gliding();
            return new Running("watching air flight control before arrival");
        } catch (RuntimeException ex) {
            return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }
}
