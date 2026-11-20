package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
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
            route.branchControl().endBranch(reason, endPlace == HunterEndPlace.LOST && route.trailObservation().confirmedTrailEnd(), endPlace, ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
