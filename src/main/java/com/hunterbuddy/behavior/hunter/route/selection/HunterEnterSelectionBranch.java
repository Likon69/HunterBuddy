package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;

final class HunterEnterSelectionBranch extends Action {
    private final HunterRoute route;

    HunterEnterSelectionBranch(HunterRoute route) { super("enter-selected-branch"); this.route = route; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            List<Long> line = route.selection().line();
            int at = Math.min(route.selection().plan().vertex(), line.size() - 1);
            int next = Math.min(at + 1, line.size() - 1);
            double heading = Math.atan2(HunterCell.z(line.get(next)) - HunterCell.z(line.get(at)), HunterCell.x(line.get(next)) - HunterCell.x(line.get(at)));
            route.branchControl().resumeBand(line.get(at), heading);
            route.runtime().regions().grid().trailMap().resume(route.selection().plan().current().id(), line.get(at), heading);
            route.runtime().regions().grid().trailMap().orient(route.selection().plan().current().id(), line.getLast());
            route.pilot().enterSelectedBranch(route.selection().plan().current().id());
            route.selection().follow();
            route.movement().reset();
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
