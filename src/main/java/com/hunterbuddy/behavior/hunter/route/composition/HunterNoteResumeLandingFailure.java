package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.orders.HunterRequireLandedDry;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeOutcome;

public final class HunterNoteResumeLandingFailure extends Action {
    private final HunterRoute route;

    public HunterNoteResumeLandingFailure(HunterRoute route) {
        super("note-resume-landing-failure");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        var sensors = ctx.sensors();
        if (HunterResumeOutcome.noteLandingFailure(HunterRequireLandedDry.notLanded(route, sensors) == null)) route.runtime().log("RESUME_LANDING_GIVEN_UP reason=" + HunterResumeOutcome.reason());
        return Success.INSTANCE;
    }
}
