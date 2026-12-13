package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;

public final class HunterAreaTransit {
    private HunterAreaTransit() {}

    public static void start(HunterRoute route, HunterFrontier frontier, TickContext ctx) {
        route.choice().beginAreaTransit(frontier);
        route.choice().forgetSavedFrontier();
        route.acquisition().markAcquired();
        aim(route, frontier, ctx);
    }

    private static void aim(HunterRoute route, HunterFrontier frontier, TickContext ctx) {
        HunterPathResult<Long> waypoint = route.movement().travelWaypoint(frontier.target(), "FRONTIER_PATH id=" + frontier.id());
        if (!(waypoint instanceof HunterPathResult.Pending<Long>)) route.movement().aim(waypoint.require(), ctx);
    }
}
