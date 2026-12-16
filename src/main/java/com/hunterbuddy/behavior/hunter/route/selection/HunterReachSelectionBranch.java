package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

final class HunterReachSelectionBranch extends Action {
    static final double ENTRY_RANGE_BLOCKS = 48;
    private final HunterRoute route;
    private final HunterSelectionAccess access;

    HunterReachSelectionBranch(HunterRoute route) { super("reach-selected-branch"); this.route = route;
        this.access = new HunterSelectionAccess(route.runtime()::log); limit(Integer.MAX_VALUE); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            int vertex = Math.min(route.selection().plan().vertex(), route.selection().line().size() - 1);
            long start = route.selection().line().get(vertex);
            BlockPos entry = route.navigation().point(start, ctx.sensors().feetY());
            if (route.movement().reached(entry, HunterMoveKind.TRANSIT)) return Success.INSTANCE;
            double away = Math.hypot(ctx.sensors().x() - entry.getX(), ctx.sensors().z() - entry.getZ());
            if (away <= ENTRY_RANGE_BLOCKS || route.movement().completedNear(entry)) {
                route.movement().finishFlightPoint();
                route.runtime().log("SELECTION_ACCESS_ENTERED id=" + route.selection().plan().current().id() + " distance=" + Math.round(away));
                return Success.INSTANCE;
            }
            String id = route.selection().plan().current().id();
            HunterPathResult<Long> path = route.movement().travelWaypoint(start, "SELECTION_ACCESS id=" + id);
            route.selection().waiting(path instanceof HunterPathResult.Pending<Long>);
            if (path instanceof HunterPathResult.Pending<Long>) return new Running("waiting for the known-terrain branch access path");
            route.movement().aim(access.waypoint(id, start, path), ctx);
            if (route.branch().legRefused()) return fail(FailureCode.UNREACHABLE, "branch access refused");
            return new Running("approaching the selected branch start");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
