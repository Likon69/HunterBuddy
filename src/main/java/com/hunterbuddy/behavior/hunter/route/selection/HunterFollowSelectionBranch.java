package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowGoal;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterGoalSource;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import java.util.List;
import net.minecraft.util.math.BlockPos;

final class HunterFollowSelectionBranch extends Action {
    private final HunterRoute route;

    HunterFollowSelectionBranch(HunterRoute route) {
        super("follow-selected-branch-to-end");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            List<Long> line = route.selection().line();
            HunterGroundPoint player = new HunterGroundPoint(ctx.sensors().x() / 16, ctx.sensors().z() / 16);
            String id = route.selection().plan().current().id();
            double width = HunterSelectionApex.width(route.selection().branch(id));
            double distance = Math.max(route.movement().trailFlightDistance(), route.settings().decimal("native-min-carrot")) / 16;
            HunterSelectionPath.Flight flight = HunterSelectionPath.ahead(line, route.selection().plan().vertex(), player, distance);
            route.selection().vertex(flight.vertex());
            BlockPos end = route.navigation().point(line.getLast(), ctx.sensors().feetY());
            boolean branchReached = flight.finished() || flight.remaining() * 16 <= HunterSelectionGoal.END_LINE_BLOCKS
                && (route.movement().reached(end, HunterMoveKind.TRANSIT)
                    || Math.hypot(ctx.sensors().x() - end.getX(), ctx.sensors().z() - end.getZ()) <= HunterSelectionGoal.END_AIR_BLOCKS);
            if (HunterSelectionGoal.compact(line, flight.vertex(), player, flight.remaining())) return compactEnd(line, flight.vertex());
            if (branchReached) return Success.INSTANCE;
            if (HunterSelectionGoal.retraces(line, flight.vertex())) {
                route.runtime().log("SELECTION_RETRACE_END vertex=" + flight.vertex() + " cells=" + line.size());
                return Success.INSTANCE;
            }
            route.branch().followHeading(flight.heading());
            HunterGrid grid = route.runtime().regions().grid();
            if (grid == null) return fail(FailureCode.UNREACHABLE, "selected branch terrain unavailable");
            HunterFrontTerrain terrain = new HunterFrontTerrain(route.navigation(), route.player(), route.session(), route.pilot(), grid);
            HunterSelectionGoal.Goal goal = HunterSelectionGoal.next(route.selection(), line, player, distance, width, flight, id, route.runtime()::log);
            List<HunterGroundPoint> points = goal.path().stream().map(point -> new HunterGroundPoint(point.x() * 16, point.z() * 16)).toList();
            for (int i = 1; i < points.size(); i++) {
                HunterGroundPoint from = points.get(i - 1), to = points.get(i);
                if (!terrain.step(HunterCell.key((int) Math.floor(from.x() / 16), (int) Math.floor(from.z() / 16)),
                    HunterCell.key((int) Math.floor(to.x() / 16), (int) Math.floor(to.z() / 16)))) return fail(FailureCode.UNREACHABLE, "selected branch forbidden-step");
            }
            route.selection().goal(new HunterFollowGoal(HunterGoalSource.BRANCH, points));
            HunterGroundPoint target = points.getLast();
            route.movement().aim(BlockPos.ofFloored(target.x(), ctx.sensors().feetY(), target.z()), ctx);
            if (route.branch().legRefused() || route.flightRecovery().flightTargetRefused(route.movement().flightTarget())) return fail(FailureCode.UNREACHABLE, "selected branch flight refused");
            return new Running("following selected branch " + (route.selection().plan().index() + 1) + "/" + route.selection().plan().steps().size());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult compactEnd(List<Long> line, int vertex) {
        boolean covered = HunterSelectionGoal.covered(route.runtime().regions().grid(), line, vertex);
        route.runtime().log("SELECTION_COMPACT covered=" + covered + " cells=" + (line.size() - vertex));
        return covered ? Success.INSTANCE : fail(FailureCode.UNREACHABLE, "compact portion not received and classified");
    }
}
