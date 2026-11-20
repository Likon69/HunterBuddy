package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterAwayFromHighway;
import java.util.Locale;

public final class HunterBeginSurvey extends Action {
    private final HunterRoute route;

    public HunterBeginSurvey(HunterRoute route) {
        super("begin-straight-survey-away-from-the-highway");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSettings settings = route.settings();
            HunterAwayFromHighway away = new HunterAwayFromHighway(route.navigation().highways());
            int round = route.search().rounds();
            double turn = Math.toRadians(settings.decimal("survey-turn-degrees"));
            double base = away.heading(route.session().dimension(), route.player().x(), route.player().z(), settings.integer("survey-probe-blocks"));
            HunterSurveyRun run = new HunterSurveyRun(route.session().dimension(), route.player().x(), route.player().z(), away.turned(base, round, turn),
                round, settings.integer("survey-max-blocks"));
            route.search().startSurvey(run);
            route.runtime().log(String.format(Locale.ROOT, "SURVEY_STARTED round=%d heading=%.1f max=%d probe=%d turnDegrees=%.1f scanTicks=%d seconds=%d",
                round, Math.toDegrees(run.heading()), run.maxBlocks(), settings.integer("survey-probe-blocks"),
                settings.decimal("survey-turn-degrees"), settings.integer("survey-scan-ticks"), settings.integer("survey-seconds")));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
