package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterEndBranch extends Action {
    private final HunterRoute route;
    private final String reason;
    private final HunterEndPlace endPlace;

    public HunterEndBranch(HunterRoute route, String reason, HunterEndPlace endPlace) {
        super("end-branch(" + reason + ")");
        this.route = route;
        this.reason = reason;
        this.endPlace = endPlace;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.branch().endBranch(reason, endPlace == HunterEndPlace.LOST && route.trailObservation().confirmedTrailEnd(), endPlace, ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
