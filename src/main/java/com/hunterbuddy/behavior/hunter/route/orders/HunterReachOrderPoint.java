package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.Objects;

public final class HunterReachOrderPoint extends Action {
    private final HunterRoute route;

    public HunterReachOrderPoint(HunterRoute route) {
        super("reach-order-point");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            long cell = route.pilot().directOrderCell();
            if (route.pilot().directOrderInView()
                || route.movement().reached(route.navigation().point(cell, ctx.sensors().feetY()), HunterMoveKind.TRANSIT)) {
                String branchId = route.pilot().directOrderBranch();
                if (branchId != null) HunterOrderedBranchEntry.enter(route, branchId, cell);
                route.pilot().finishDirectOrder("done", "click in view");
                return Success.INSTANCE;
            }
            HunterPathResult<Long> path = route.movement().travelWaypoint(cell, "ORDER_DIRECT");
            if (path instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the direct order path");
            boolean direct = path instanceof HunterPathResult.None<Long> none && none.reason() != HunterPathReason.HIGHWAY;
            route.movement().aim(direct ? cell : path.require(), ctx);
            if (route.branch().legRefused()) return refuse("branch access refused");
            return new Running("flying to the ordered point");
        } catch (OperationFailure ex) { return refuse(ex.getMessage()); }
        catch (RuntimeException ex) { return refuse(Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult refuse(String reason) {
        route.branch().clearLegRefusal();
        route.pilot().finishDirectOrder("refused", reason);
        return Success.INSTANCE;
    }
}
