package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterBeginGroupSearch extends Action {
    private final HunterRoute route;
    private final HunterSearchRequest.Reason reason;

    public HunterBeginGroupSearch(HunterRoute route, HunterSearchRequest.Reason reason) {
        super("begin-group-search(" + reason + ")");
        this.route = route;
        this.reason = reason;
    }

    private long crossed(HunterDimension known) {
        return route.skipMemory().skipsStream().filter(node -> node.dimension() == known && node.skip() == HunterNode.Skip.EXPLORED).count();
    }

    private void logBranches() {
        long stranded = route.choice().ledger().parkedOutside(route.session().dimension());
        if (stranded > 0) route.runtime().log("OTHER_DIMENSION_BRANCHES_STRANDED dim=" + route.session().dimension() + " open=" + stranded
            + (route.crossingRun().crossingHold().crossingRefused() ? " crossingRefused=" + route.crossingRun().crossingHold().crossingRefusal() : " ownPortal=unreachable-or-used"));
        for (HunterDimension known : HunterDimension.values()) route.runtime().log(route.choice().ledger().summary(known, crossed(known)));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (reason == HunterSearchRequest.Reason.EXHAUSTED) logBranches();
            route.search().begin(new HunterSearchRequest(route.session().dimension(), ctx.tick(), reason));
            route.acquisition().clearEmptyVerdicts();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
