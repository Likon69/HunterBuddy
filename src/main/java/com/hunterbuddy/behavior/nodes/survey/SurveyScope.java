package com.hunterbuddy.behavior.nodes.survey;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.FarmerZoneLookup;
import com.hunterbuddy.behavior.mc.survey.SurveyContext;

public final class SurveyScope extends Decorator {
    private final SurveyContext survey;

    public SurveyScope(SurveyContext survey, Node child) {
        super("survey-in-captured-world", child);
        this.survey = survey;
    }

    @Override
    protected void onStart(TickContext ctx) {
        survey.zone = null;
        survey.step = null;
        survey.budgetRefused = false;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (!survey.worldKey.equals(survey.world.storageKey())) return fail(FailureCode.REFUSED, "survey world or dimension changed");
        if (survey.zone != null && survey.step != null) {
            FarmerZoneLookup.Resolved current = survey.lookup.resolve(survey.step.hint());
            if (!current.ok()) {
                survey.result = "Invalid Xaero zone: " + current.refusal();
                return fail(FailureCode.REFUSED, survey.result);
            }
            if (!survey.zone.sameFootprint(current.zone())) {
                survey.result = "Xaero zone moved: new coverage must be verified";
                survey.zone = current.zone();
                return fail(FailureCode.NO_PROGRESS, survey.result);
            }
        }
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) {
            survey.budgetRefused = failure.code() == FailureCode.BUDGET;
            survey.result = failure.reason() + (survey.coverage == null ? "" : "; " + survey.coverageReport())
                + "; absence of material has not been established";
        }
        return result;
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        if (survey.scanner != null) survey.scanner.resumed();
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        if (survey.scanner != null && survey.world.available() && survey.worldKey.equals(survey.world.storageKey())) {
            survey.scanner.save(ctx);
        }
    }
}
