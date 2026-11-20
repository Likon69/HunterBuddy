package com.hunterbuddy.behavior.farmer.survey;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class InitializeSurvey extends Action {
    private final SurveyContext survey;
    private long startedAt;

    public InitializeSurvey(SurveyContext survey) {
        super("resolve-current-FarmerBuddy-step-and-zone");
        this.survey = survey;
        limit(2400);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        startedAt = ctx.tick();
        survey.beginInitialization();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (!survey.worldKey().equals(survey.world().storageKey())) return fail(FailureCode.REFUSED, "survey world changed");
        if (!survey.mission().isDone()) {
            if (ctx.tick() - startedAt > 100) return fail(FailureCode.TIMEOUT, "FarmerBuddy mission loading exceeded 5 seconds");
            return new Running("loading current FarmerBuddy step");
        }
        try {
            if (survey.coverage() == null) survey.resolve(ctx);
            if (!survey.coverage().initialize()) return new Running("enumerating chunks intersecting the Xaero polygon");
            survey.startScanning();
            ctx.bb().remove(ctx.owner(), survey.verifiedSite());
            return Success.INSTANCE;
        } catch (RuntimeException ex) {
            return fail(FailureCode.REFUSED, "cannot initialize survey: " + ex.getMessage());
        }
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        startedAt += ticks;
    }
}
