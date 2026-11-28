package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterArrivalObsidian {
    private static final String REASON = "obsidian required for the arrival portal footing";

    private HunterArrivalObsidian() {}

    static boolean requiresSupply(boolean footingNeeded, int obsidian) { return footingNeeded && obsidian <= 0; }

    static boolean mustWait(boolean required, boolean regearCanSupply) { return required && regearCanSupply; }

    public static boolean required(HunterRoute route) {
        if (HunterArrivalPortalKind.of(route) == null) return false;
        HunterPortalShape shape = HunterPortalShape.nearby(route.world(), route.world().feet());
        boolean footing = shape != null && shape.contains(route.world().feet()) && HunterFootingCell.find(route.world(), shape, route.player().x(), route.player().z()) != null;
        return requiresSupply(footing, route.player().obsidian());
    }

    public static boolean regearCanSupply(HunterRoute route) { return !route.regear().obsidianExhausted() && route.regear().failure() == null; }

    public static boolean mustWait(HunterRoute route) { return mustWait(required(route), regearCanSupply(route)); }

    public static void beginWait(HunterRoute route, TickContext ctx) {
        route.runtime().log("ARRIVAL_FOOTING_WAIT reason=missing-obsidian");
        route.crossingRun().crossingHold().waitForArrivalObsidian(route.session().dimension());
        if (!route.regear().regearRequested()) route.regear().request(ctx, REASON);
    }
}
