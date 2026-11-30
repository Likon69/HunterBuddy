package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class HunterJudgePortalExit extends Action {
    private final HunterNativeCourse course;

    public HunterJudgePortalExit(HunterNativeCourse course) {
        super("judge-the-portal-exit-before-the-handoff");
        this.course = course;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        course.portalTakeoff().noteHandoffFailed(ctx.sensors());
        return Success.INSTANCE;
    }
}
