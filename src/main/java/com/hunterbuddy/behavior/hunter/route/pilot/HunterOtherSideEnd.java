package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;

final class HunterOtherSideEnd {
    private final HunterRouteSession session;
    private final HunterPassageZones passageZones;
    private final HunterPilotOrders orders;
    private final HunterCurrentReturn current;
    private final HunterExitPeeks peeks;
    private final HunterReturnWhy why;
    private final HunterExitRegistry exits;
    private final HunterRouteRuntime runtime;
    private boolean logged;

    HunterOtherSideEnd(HunterRouteSession session, HunterPassageZones passageZones, HunterPilotOrders orders, HunterCurrentReturn current,
                       HunterExitPeeks peeks, HunterReturnWhy why, HunterExitRegistry exits, HunterRouteRuntime runtime) {
        this.session = session;
        this.passageZones = passageZones;
        this.orders = orders;
        this.current = current;
        this.peeks = peeks;
        this.why = why;
        this.exits = exits;
        this.runtime = runtime;
    }

    boolean reached(HunterFrontPath.Found closed) {
        boolean ended = session.dimension() == HunterDimension.OVERWORLD && passageZones.openCrossing() != null && !orders.forcedActive()
            && !current.active() && peeks.current() == null && ("closed".equals(why.cause()) || "dead-end".equals(why.cause()))
            && closed.census().view() == 0 && closed.census().far() == 0;
        if (ended && !logged) passageZones.endSide();
        if (ended && !logged) runtime.log("OTHER_SIDE_ENDED dimension=" + session.dimension() + " near=0 far=0 exits=" + exits.open(session.dimension()).size()
            + " cause=" + why.cause());
        logged = ended;
        return ended;
    }
}
