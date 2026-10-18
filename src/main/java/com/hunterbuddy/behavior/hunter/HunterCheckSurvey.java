package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.ArrayList;
import java.util.List;

public final class HunterCheckSurvey extends Node {
    private final HunterCheckContext check;
    private final List<Integer> unremembered = new ArrayList<>();
    private HunterSurveyScan scan;
    private long deadline;

    public HunterCheckSurvey(HunterCheckContext check) { super("hunter-check-survey-arrival-surroundings"); this.check = check; }

    @Override
    protected void onStart(TickContext ctx) {
        var route = check.route;
        long seconds = Math.min(route.settings.integer("portal-survey-seconds"), route.settings.integer("portal-stage-seconds") / 2);
        deadline = ctx.nowMs() + seconds * 1000L;
        unremembered.clear();
        scan = new HunterSurveyScan(route.world, check.destination.block(), check.destinationPortal,
            route.world.client().options.getClampedViewDistance(), this::found);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        var route = check.route;
        boolean complete = scan.step(route.settings.integer("portal-scan-budget"));
        unremembered.removeIf(this::remember);
        if (!(complete && unremembered.isEmpty()) && ctx.nowMs() < deadline) return new Running("surveying received chunks around the arrival portal");
        for (int index : unremembered) route.runtime.log("PORTAL_SEEN_NOT_REMEMBERED check=" + check.id
            + " pos=" + check.sightings.get(index).position().block().toShortString());
        route.runtime.log("PORTAL_SURVEY_DONE check=" + check.id + " chunks=" + scan.scanned() + "/" + scan.total()
            + " complete=" + complete + " seen=" + check.sightings.size());
        return Success.INSTANCE;
    }

    private void found(HunterPortalSighting sighting) {
        int index = check.sightings.size();
        check.sightings.add(sighting);
        check.flags.add("OLD_PORTAL_NEARBY");
        check.route.runtime.portalSeen(check, index);
        check.route.runtime.readFrame(HunterDimension.OVERWORLD, "check:" + check.id + ":seen:" + index,
            sighting.position().block(), sighting.lit());
        if (sighting.lit()) unremembered.add(index);
    }

    private boolean remember(int index) {
        var runtime = check.route.runtime;
        HunterCheckPoint position = check.sightings.get(index).position();
        if (!runtime.regionReady(HunterDimension.OVERWORLD, position.x(), position.z())) return false;
        runtime.rememberPortal(HunterDimension.OVERWORLD, new HunterPortal("check:" + check.id + ":seen:" + index,
            position.x(), position.y(), position.z(), HunterPortal.Source.OBSERVED, System.currentTimeMillis()));
        return true;
    }
}
