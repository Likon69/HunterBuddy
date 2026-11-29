package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import java.util.List;

public final class HunterNearestBranch {
    private HunterNearestBranch() {}

    public static HunterSearchTarget find(HunterRoute route, int feetY) {
        HunterFrontier branch = route.choice().nearestUnknownPath(candidate -> !route.search().rejected(candidate.id()) && route.flightRecovery().flightTargetAllowed(target(route, candidate).point(feetY)));
        return branch == null ? null : target(route, branch);
    }

    private static HunterSearchTarget target(HunterRoute route, HunterFrontier branch) {
        return new HunterSearchTarget(HunterSearchTarget.Kind.ISLAND, route.session().dimension(), HunterCell.x(branch.target()), HunterCell.z(branch.target()),
            branch.id(), List.of(branch.id()));
    }
}
