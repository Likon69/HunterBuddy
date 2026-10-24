package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterBeginGroupSearch extends Action {
    private final HunterRoute route;
    private final HunterSearchRequest.Reason reason;

    public HunterBeginGroupSearch(HunterRoute route, HunterSearchRequest.Reason reason) {
        super("begin-group-search(" + reason + ")");
        this.route = route;
        this.reason = reason;
    }

    private long crossed(HunterDimension known) {
        return route.skips.stream().filter(node -> node.dimension == known && node.skip == HunterNode.Skip.EXPLORED).count();
    }

    private void logBranches() {
        long stranded = route.ledger.parkedOutside(route.dimension());
        if (stranded > 0) route.runtime.log("OTHER_DIMENSION_BRANCHES_STRANDED dim=" + route.dimension() + " open=" + stranded
            + (route.crossingRefused ? " crossingRefused=" + route.crossingRefusal : " ownPortal=unreachable-or-used"));
        for (HunterDimension known : HunterDimension.values()) route.runtime.log(route.ledger.summary(known, crossed(known)));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (reason == HunterSearchRequest.Reason.EXHAUSTED) logBranches();
            route.search.begin(new HunterSearchRequest(route.dimension(), ctx.tick(), reason));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
