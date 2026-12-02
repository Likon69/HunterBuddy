package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.lead.HunterLeadOutcome;
import java.util.Objects;

public final class HunterResumeLine extends Action {
    private final HunterRoute route;

    public HunterResumeLine(HunterRoute route) {
        super("resume-line-after-lead");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterLineDetour detour = route.lineRun().detour();
        try {
            String unresolved = HunterLeadOutcome.unresolvedReason(route);
            if (unresolved != null) route.runtime().log("LEAD_UNRESOLVED reason=" + unresolved + " crossing=" + detour.crossingId());
            if (detour.otherDimension()) detour.lose(unresolved == null ? "dimension-changed" : unresolved);
            else {
                route.branchControl().clearBranch();
                route.acquisition().deferAcquisition();
                detour.resume(detour.resumeReason());
            }
            return Success.INSTANCE;
        } catch (RuntimeException ex) {
            detour.lose("resume-failed");
            return fail(FailureCode.REFUSED, Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }
}
