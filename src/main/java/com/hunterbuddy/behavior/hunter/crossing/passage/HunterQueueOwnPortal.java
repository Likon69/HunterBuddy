package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterQueueOwnPortal extends Action {
    private final HunterRoute route;

    public HunterQueueOwnPortal(HunterRoute route) { super("queue-own-portal"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPortal portal = route.ownPortals().nearestUnused();
            if (portal == null) return fail(FailureCode.NO_OPTION, "no reachable own portal for the other-dimension branches");
            route.ownPortals().queue(portal);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
