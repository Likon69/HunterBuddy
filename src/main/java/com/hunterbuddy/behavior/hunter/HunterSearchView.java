package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;

final class HunterSearchView {
    private final HunterRoute route;
    private final HunterAirApproach targetApproach;

    HunterSearchView(HunterRoute route, HunterAirApproach targetApproach) {
        this.route = route;
        this.targetApproach = targetApproach;
    }

    boolean targetReached() {
        HunterSearchTarget target = route.search.target.get();
        if (target == null) return false;
        int vd = route.vd();
        if (route.distance(HunterCell.key(target.chunkX(), target.chunkZ())) > vd) return false;
        return Double.isFinite(route.navigation.trailDistance(route.runtime.regions().grid(), route.dimension(), route.x(), route.z(), vd));
    }

    boolean targetPassed(Sensors sensors) { return route.search.targetPresent() && targetApproach.passed(sensors); }

    boolean surveyLengthReached() {
        HunterSurveyRun run = route.search.survey.get();
        return run != null && run.exhausted(route.player.x(), route.player.z());
    }
}
