package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;

final class HunterTrailHeadings {
    private final HunterPilotPosition position;
    private final HunterBranchRun branch;
    private final HunterPlayerView player;

    Double branchTangent() {
        Double established = position.grid().trailMap().establishedTangent();
        if (established != null) return established;
        double tangent = position.grid().trailMap().tangent();
        return Double.isFinite(tangent) ? tangent : null;
    }

    double branchHeading() {
        double tangent = position.grid().trailMap().tangent();
        return Double.isFinite(tangent) ? tangent : position.grid().trailMap().travelHeading();
    }

    double carriedHeading() {
        Double flown = position.grid().trailMap().followedHeading();
        return flown != null ? flown : branch.acquisitionHeading();
    }

    int midView() {
        return Math.max(1, HunterTrailFronts.radius(position.grid(), player.viewDistance()) / 2);
    }

    HunterTrailHeadings(HunterPilotPosition position, HunterBranchRun branch, HunterPlayerView player) {
        this.position = position;
        this.branch = branch;
        this.player = player;
    }
}
