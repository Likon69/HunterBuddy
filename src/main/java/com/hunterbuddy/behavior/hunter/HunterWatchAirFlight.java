package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterWatchAirFlight extends Action {
    private final HunterRoute route;
    private boolean owned;

    public HunterWatchAirFlight(HunterRoute route) {
        super("watch-air-flight-control");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    boolean stopped() { return owned && !route.outputs.ownElytra(); }

    void handOff() { owned = false; }

    @Override
    protected void onActionStart(TickContext ctx) { owned = false; }

    @Override
    protected void onReset() { owned = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            owned |= route.outputs.ownElytra();
            return new Running("watching air flight control before arrival");
        } catch (RuntimeException ex) {
            return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }
}
