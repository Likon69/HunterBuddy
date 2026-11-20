package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterFinishBox extends Action {
    private final HunterRoute route;

    public HunterFinishBox(HunterRoute route) {
        super("finish-box");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegearBox box = route.regear().box();
            box.markBuilt();
            route.regear().recovery().noteBoxEstablished();
            route.runtime().log("REGEAR_BOX_BUILT center=" + box.center().toShortString() + " placed=" + box.placed().size() + " missing=" + box.missing(route.world()));
            route.regear().save(ctx, "box-built");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
