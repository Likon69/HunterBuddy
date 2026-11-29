package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeOutcome;

public final class HunterFinishResumeRecovery extends Action {
    private final HunterRoute route;

    public HunterFinishResumeRecovery(HunterRoute route) {
        super("finish-resume-recovery");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.runtime().log("RESUME_RECOVERED reason=" + HunterResumeOutcome.reason());
        HunterResumeOutcome.completeRecovery();
        return Success.INSTANCE;
    }
}
