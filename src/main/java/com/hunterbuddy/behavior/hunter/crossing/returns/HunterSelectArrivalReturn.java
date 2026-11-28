package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterSelectArrivalReturn extends Action {
    private final HunterRoute route;

    public HunterSelectArrivalReturn(HunterRoute route) { super("select-arrival-portal-return"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterCrossing crossing = route.passageZones().openCrossing();
            HunterArrivalPortalKind kind = HunterArrivalPortalKind.of(route);
            if (crossing == null || kind != HunterArrivalPortalKind.SHAPE) return fail(FailureCode.NO_OPTION, "no hunter-shaped arrival portal to return through");
            if (route.crossingRun().crossingHold().returnRetryWaiting()) return new com.hunterbuddy.behavior.core.result.Running("waiting before the next arrival return attempt");
            if (HunterArrivalObsidian.mustWait(route)) return Success.INSTANCE;
            route.crossingRun().selectSkip(new HunterCheckContext(route, crossing));
            route.runtime().log("ARRIVAL_HUNTER_PORTAL_RETURN reason=" + kind.name().toLowerCase(java.util.Locale.ROOT) + " crossing=" + crossing.id());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
