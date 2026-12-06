package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterParkBranchForCrossing extends Action {
    private final HunterRoute route;

    public HunterParkBranchForCrossing(HunterRoute route) {
        super("park-branch-for-crossing");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterNode node = route.skipMemory().nowBest();
            if (node == null) return fail(FailureCode.NO_OPTION, "no crossing candidate to cross at once");
            if (HunterPortalMaterials.skipRefusal(route.player(), route.settings()) != null) return Success.INSTANCE;
            route.branchControl().parkForCrossing(node);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
