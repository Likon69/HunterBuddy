package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.ArrayList;
import java.util.List;

final class HunterFollowSelectionBranch extends Action {
    private final HunterRoute route;
    private final HunterKnownFollow known;

    HunterFollowSelectionBranch(HunterRoute route) {
        super("follow-selected-branch-to-end");
        this.route = route;
        known = new HunterKnownFollow(route.runtime::log);
        limit(Integer.MAX_VALUE);
    }

    @Override protected void onActionStart(TickContext ctx) { known.clear(); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            List<Long> line = route.selection.line();
            int at = Math.min(route.selection.plan().vertex(), line.size() - 1);
            HunterGroundPoint player = new HunterGroundPoint(ctx.sensors().x() / 16, ctx.sensors().z() / 16);
            int last = Math.min(line.size(), at + 5);
            at += (int) HunterPolyline.project(line.subList(at, last), player).cursor();
            route.selection.vertex(at);
            if (at + 1 < line.size()) route.heading = Math.atan2(HunterCell.z(line.get(at + 1)) - HunterCell.z(line.get(at)),
                HunterCell.x(line.get(at + 1)) - HunterCell.x(line.get(at)));
            if (at >= line.size() - 2 && route.movement.reached(route.navigation.point(line.getLast(), ctx.sensors().feetY()), HunterMoveKind.TRANSIT)) return Success.INSTANCE;
            HunterGrid grid = route.runtime.regions().grid();
            if (grid == null) return fail(FailureCode.UNREACHABLE, "selected branch terrain unavailable");
            HunterFrontTerrain terrain = new HunterFrontTerrain(route, grid);
            var path = known.selected(route.selection.plan().current().id(), line.subList(at, line.size()), terrain);
            if (path.isEmpty()) return fail(FailureCode.UNREACHABLE, "KNOWN_STOP: " + known.stopped());
            List<Long> cells = path.get().path();
            List<HunterGroundPoint> points = new ArrayList<>(List.of(new HunterGroundPoint(ctx.sensors().x(), ctx.sensors().z())));
            cells.forEach(cell -> points.add(new HunterGroundPoint((HunterCell.x(cell) + .5) * 16, (HunterCell.z(cell) + .5) * 16)));
            route.selection.goal(new HunterFollowGoal(HunterGoalSource.BRANCH, points));
            route.aim(cells.getLast(), ctx);
            if (route.legRefused || route.flightTargetRefused()) return fail(FailureCode.UNREACHABLE, "selected branch flight refused");
            return new Running("following selected branch " + (route.selection.plan().index() + 1) + "/" + route.selection.plan().steps().size());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
