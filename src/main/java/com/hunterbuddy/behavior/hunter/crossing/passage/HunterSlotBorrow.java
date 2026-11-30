package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.world.WorldReader;

final class HunterSlotBorrow {
    enum Outcome { FIRED, NOT_ACCEPTED, REFUSED }

    private final HunterRoute route;
    private String refusal = "";
    private boolean notAcceptedNoted;

    HunterSlotBorrow(HunterRoute route) { this.route = route; }

    static boolean mayFire(boolean gliding, boolean due, boolean stopDue, boolean lookingStraightUp) { return gliding && due && !stopDue && lookingStraightUp; }

    static int nextDuration(WorldReader world) { return HunterRocketPush.duration(world); }

    String refusal() { return refusal; }

    Outcome fire(TickContext ctx) {
        FailureCode supply = route.outputs().flight().swappedRocketRefusal();
        if (supply != null) {
            refusal = "rocket-refused " + supply;
            return Outcome.REFUSED;
        }
        route.outputs().noteSlotBorrow(route.outputs().nativeTick());
        if (!route.outputs().flight().rocketBySlotSwap(ctx)) {
            if (!notAcceptedNoted) route.runtime().log("ROCKET_ASCENT stage=rocket-not-accepted");
            notAcceptedNoted = true;
            return Outcome.NOT_ACCEPTED;
        }
        refusal = "";
        notAcceptedNoted = false;
        return Outcome.FIRED;
    }
}
