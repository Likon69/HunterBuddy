package com.hunterbuddy.behavior.nodes.survey;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.survey.SurveyContext;

public final class ObserveSurvey extends Action {
    private final SurveyContext survey;

    public ObserveSurvey(SurveyContext survey) {
        super("measure-already-loaded-zone-chunks");
        this.survey = survey;
        limit(2400);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (ctx.sensors().gliding()) return Success.INSTANCE;
        survey.scanner.tick(ctx);
        if (survey.best() != null || survey.scanner.idle()) return Success.INSTANCE;
        return new Running(survey.coverageReport());
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        survey.scanner.resumed();
    }
}
