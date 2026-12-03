package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class HunterBeginSelectionBranch extends Action {
    private final HunterRoute route;
    private CompletableFuture<Map<String, HunterTrailMap.Branch>> reading;

    HunterBeginSelectionBranch(HunterRoute route) { super("begin-selected-branch"); this.route = route; limit(route.settings().integer("acquire-seconds") * 20); }

    @Override protected String target(TickContext ctx) { return route.selection().plan().index() + ":" + route.selection().plan().current().id(); }

    @Override protected void onActionStart(TickContext ctx) { reading = null; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSelectionPlan plan = route.selection().plan();
            HunterSelectionPlan.Step step = plan.current();
            if (step.start() == null) return fail(FailureCode.UNREACHABLE, "branch metadata unavailable");
            HunterTrailMap.Branch branch = route.selection().branch(step.id());
            if (branch == null) {
                if (reading == null) reading = route.runtime().regions().selectionBranches(List.of(step.id()));
                if (!reading.isDone()) return new Running("reading the selected branch path");
                branch = reading.join().get(step.id());
            }
            if (branch == null) return fail(FailureCode.UNREACHABLE, "branch no longer available");
            route.selection().prepared(step, branch);
            List<Long> line = step.reverse() ? branch.line().reversed() : branch.line();
            if (step.path() != null) line = step.path();
            else {
                int start = line.indexOf(step.start()), end = line.indexOf(step.end());
                if (start < 0 || end <= start) return fail(FailureCode.UNREACHABLE, "planned branch endpoints no longer available");
                line = line.subList(start, end + 1);
            }
            if (plan.vertex() >= line.size()) return fail(FailureCode.UNREACHABLE, "saved branch cursor outside planned path");
            route.branchControl().clearBranch();
            route.acquisition().markAcquired();
            route.navigation().paths().forget();
            route.selection().access(line);
            route.runtime().log("SELECTION_BRANCH " + (plan.index() + 1) + "/" + plan.steps().size() + " id=" + step.id() + " start");
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
