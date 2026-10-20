package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterSurveyZone extends Action {
    private final HunterRoute route;

    public HunterSurveyZone(HunterRoute route) {
        super("survey-modern-zone");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterModernTrail modern = route.modernTrail;
            if (modern == null) return fail(FailureCode.REFUSED, "no modern trail selected");
            if (modern.survey == null) modern.survey = new HunterZoneSurvey(route.dimension(), HunterCell.key(route.x(), route.z()),
                route.heading, route.settings.integer("modern-zone-ring-chunks"), ctx.nowMs());
            HunterZoneSurvey survey = modern.survey;
            long point = survey.target();
            route.aim(point, ctx);
            route.heading = Math.atan2(HunterCell.z(point) * 16.0 + 8 - ctx.sensors().z(), HunterCell.x(point) * 16.0 + 8 - ctx.sensors().x());
            if (route.distance(point) >= 2) return new Running("following the modern zone square spiral");
            survey.reachedPoint();
            route.noteZonePoint(ctx, point);
            HunterGrid grid = route.runtime.regions().grid();
            if (survey.expired(ctx.nowMs(), route.settings.integer("modern-zone-max-seconds")) || survey.ringFinished()
                && (survey.radiusReached(route.settings.integer("modern-zone-max-radius-chunks")) || survey.trailShare(grid, route.navigation, route.tuning()) < .5)) {
                route.addModernFrontiers(survey.exits(grid, route.navigation, route.tuning()));
                route.surveyedZones.add(survey.surveyed());
                route.endBranch("modern zone surveyed", false, ctx);
                return Success.INSTANCE;
            }
            if (survey.ringFinished()) survey.nextRing();
            return new Running("modern zone spiral point reached");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
