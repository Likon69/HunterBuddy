package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.ArrayList;
import java.util.List;

public final class HunterSurveyArrival extends Action {
    private final HunterCheckContext check;
    private final List<Integer> unremembered = new ArrayList<>();
    private HunterSurveyScan scan;
    private long deadline;

    public HunterSurveyArrival(HunterCheckContext check) {
        super("survey-arrival"); this.check = check;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { scan = null; unremembered.clear(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            var route = check.route;
            if (scan == null) {
                long seconds = Math.min(route.settings.integer("portal-survey-seconds"), route.settings.integer("portal-stage-seconds") / 2);
                deadline = ctx.nowMs() + seconds * 1000L;
                scan = new HunterSurveyScan(route.world, check.destination.block(), check.destinationPortal,
                    route.world.client().options.getClampedViewDistance(), this::found);
            }
            boolean complete = scan.step(route.settings.integer("portal-scan-budget"));
            unremembered.removeIf(this::remember);
            if (!(complete && unremembered.isEmpty()) && ctx.nowMs() < deadline) return new Running("surveying received chunks around the arrival portal");
            for (int index : unremembered) route.runtime.log("PORTAL_SEEN_NOT_REMEMBERED check=" + check.id
                + " pos=" + check.sightings.get(index).position().block().toShortString());
            route.runtime.log("PORTAL_SURVEY_DONE check=" + check.id + " chunks=" + scan.scanned() + "/" + scan.total()
                + " complete=" + complete + " seen=" + check.sightings.size());
            check.surveyed = true;
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void found(HunterPortalSighting sighting) {
        int index = check.sightings.size();
        check.sightings.add(sighting);
        check.flags.add("OLD_PORTAL_NEARBY");
        check.route.runtime.checks().portalSeen(check, index);
        check.route.runtime.checks().readFrame(HunterDimension.OVERWORLD, "check:" + check.id + ":seen:" + index,
            sighting.position().block(), sighting.lit());
        if (sighting.lit()) unremembered.add(index);
    }

    private boolean remember(int index) {
        var runtime = check.route.runtime;
        HunterCheckPoint position = check.sightings.get(index).position();
        if (!runtime.regions().regionReady(HunterDimension.OVERWORLD, position.x(), position.z())) return false;
        runtime.checks().rememberPortal(HunterDimension.OVERWORLD, new HunterPortal("check:" + check.id + ":seen:" + index,
            position.x(), position.y(), position.z(), HunterPortal.Source.OBSERVED, System.currentTimeMillis()));
        return true;
    }
}
