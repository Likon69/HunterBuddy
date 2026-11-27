package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

final class HunterSearchView {
    private final HunterRoute route;
    private final HunterAirApproach targetApproach;

    HunterSearchView(HunterRoute route, HunterAirApproach targetApproach) {
        this.route = route;
        this.targetApproach = targetApproach;
    }

    boolean targetReached() {
        HunterSearchTarget target = route.search().target();
        if (target == null || target.kind() == HunterSearchTarget.Kind.USER_LINE) return false;
        int vd = route.navigation().vd();
        if (route.navigation().distance(HunterCell.key(target.chunkX(), target.chunkZ())) > vd) return false;
        return Double.isFinite(route.navigation().trailDistance(route.runtime().regions().grid(), route.session().dimension(), route.navigation().x(), route.navigation().z(), vd));
    }

    boolean targetPassed(Sensors sensors) { return route.search().targetPresent() && !route.lineRun().lineActive() && targetApproach.passed(sensors); }

    boolean lineVertexReached(Sensors sensors) {
        return route.lineRun().lineActive() && route.search().targetPresent() && !sensors.gliding() && !HunterSearchTree.overworldLine(route)
            && (targetApproach.distance(sensors) <= route.settings().decimal("air-arrival-blocks") || targetApproach.passedOnItsOwnDirection(sensors));
    }

    boolean surveyLengthReached() {
        HunterSurveyRun run = route.search().survey();
        return run != null && run.exhausted(route.player().x(), route.player().z());
    }
}
