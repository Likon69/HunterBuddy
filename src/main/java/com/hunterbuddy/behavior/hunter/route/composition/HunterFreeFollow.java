package com.hunterbuddy.behavior.hunter.route.composition;

public final class HunterFreeFollow {
    private HunterFreeFollow() {}

    public static boolean on(HunterRoute route) {
        return !route.selection().active() && !route.lineRun().lineActive() && !route.branch().frontierChosen()
            && !route.acquisition().returningToAnchor() && !route.branch().returnToTrailDue() && !route.crossingApproach().crossingApproachActive();
    }
}
