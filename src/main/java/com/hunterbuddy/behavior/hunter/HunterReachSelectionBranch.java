package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterReachSelectionBranch extends Action {
    private final HunterRoute route;

    HunterReachSelectionBranch(HunterRoute route) { super("reach-selected-branch"); this.route = route; limit(Integer.MAX_VALUE); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            int vertex = Math.min(route.selection.plan().vertex(), route.selection.line().size() - 1);
            long start = route.selection.line().get(vertex);
            if (route.movement.reached(route.navigation.point(start, ctx.sensors().feetY()), HunterMoveKind.TRANSIT)) return Success.INSTANCE;
            HunterPathResult<Long> path = route.travelWaypoint(start, "SELECTION_ACCESS id=" + route.selection.plan().current().id());
            route.selection.waiting(path instanceof HunterPathResult.Pending<Long>);
            if (path instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the known-terrain branch access path");
            route.aim(path.require(), ctx);
            if (route.legRefused) return fail(FailureCode.UNREACHABLE, "branch access refused");
            return new Running("approaching the selected branch start");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
