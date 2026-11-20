package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteSurveyEnded extends Action {
    public enum End { TRAIL, LENGTH, FAILED }

    private final HunterRoute route;
    private final End end;

    public HunterNoteSurveyEnded(HunterRoute route, End end) {
        super("note-survey-ended(" + end + ")");
        this.route = route;
        this.end = end;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSurveyRun run = route.search().survey();
            route.runtime().log("SURVEY_END reason=" + end + " round=" + run.round());
            if (end == End.TRAIL) {
                route.acquisition().beginArrivalAcquisition(run.heading());
                route.search().finishSurvey();
                route.search().end("SURVEY_TRAIL");
            } else route.search().finishSurvey();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
