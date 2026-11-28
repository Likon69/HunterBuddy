package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterAwaitArrivalObsidian extends Action {
    private final HunterRoute route;

    public HunterAwaitArrivalObsidian(HunterRoute route) {
        super("await-arrival-obsidian");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterCrossingHold hold = route.crossingRun().crossingHold();
            if (!HunterArrivalObsidian.required(route)) {
                hold.giveUpArrivalObsidian(HunterCrossingHold.ArrivalWaitEnd.FOOTING_GONE);
                return Success.INSTANCE;
            }
            if (!HunterArrivalObsidian.regearCanSupply(route)) {
                hold.giveUpArrivalObsidian(HunterCrossingHold.ArrivalWaitEnd.OBSIDIAN_UNAVAILABLE);
                return Success.INSTANCE;
            }
            if (!hold.awaitingArrivalObsidian()) HunterArrivalObsidian.beginWait(route, ctx);
            return new Running("waiting for the regear to bring obsidian for the arrival footing");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
