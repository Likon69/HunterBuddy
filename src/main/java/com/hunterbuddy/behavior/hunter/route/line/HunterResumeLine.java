package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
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
            if (detour.otherDimension()) detour.release("dimension-changed");
            else {
                route.branchControl().clearBranch();
                route.acquisition().deferAcquisition();
                detour.resume(detour.resumeReason());
            }
            return Success.INSTANCE;
        } catch (RuntimeException ex) {
            detour.release("resume-failed");
            return fail(FailureCode.REFUSED, Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }
}
