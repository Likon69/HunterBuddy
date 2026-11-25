package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import java.util.List;
import java.util.Optional;

final class HunterBehindFront {
    private static final long NO_FRONT = Long.MIN_VALUE;

    private final HunterCurrentReturn current;
    private final HunterExitPeeks peeks;
    private final HunterPilotOrders orders;
    private final HunterFrontDeparture frontDeparture;
    private final HunterPilotGoals goalsRun;
    private final HunterReturnWhy why;
    private final HunterRouteRuntime runtime;
    private long behindCell = NO_FRONT;

    HunterBehindFront(HunterCurrentReturn current, HunterExitPeeks peeks, HunterPilotOrders orders, HunterFrontDeparture frontDeparture,
                      HunterPilotGoals goalsRun, HunterReturnWhy why, HunterRouteRuntime runtime) {
        this.current = current;
        this.peeks = peeks;
        this.orders = orders;
        this.frontDeparture = frontDeparture;
        this.goalsRun = goalsRun;
        this.why = why;
        this.runtime = runtime;
    }

    Optional<HunterFrontPath.Found> take(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain, String cause) {
        boolean applies = !current.active() && peeks.current() == null && !orders.forcedActive() && !frontDeparture.active()
            && ("closed".equals(cause) || "dead-end".equals(cause))
            && (closed.outcome() == HunterFrontPath.Outcome.CLOSED || closed.outcome() == HunterFrontPath.Outcome.DEAD_END);
        Optional<HunterFrontPath.Found> found = applies ? behindPlan(closed, here, terrain) : Optional.empty();
        why.behind(applies, found.isPresent());
        if (found.isEmpty()) {
            behindCell = NO_FRONT;
            return found;
        }
        long chosen = found.get().path().getLast();
        if (chosen != behindCell) {
            behindCell = chosen;
            runtime.log("BEHIND_FRONT_TAKEN depth=" + closed.others().stream().filter(other -> other.cell() == chosen).mapToInt(HunterFrontPath.Other::depth).findFirst().orElse(-1) + " path=" + found.get().path().size() + " cause=" + cause);
        }
        return found;
    }

    private Optional<HunterFrontPath.Found> behindPlan(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        HunterFrontPath.Other nearest = null;
        for (HunterFrontPath.Other other : closed.others()) {
            if ("fork".equals(other.origin()) && other.attach() == here && (nearest == null || other.depth() < nearest.depth())) nearest = other;
        }
        if (nearest == null || nearest.fragment().size() < 2) return Optional.empty();
        List<Long> path = List.copyOf(nearest.fragment().subList(1, nearest.fragment().size()));
        HunterFrontPath.Other taken = nearest;
        List<HunterFrontPath.Other> rest = closed.others().stream().filter(other -> other != taken).toList();
        HunterFrontPath.Found plan = new HunterFrontPath.Found(HunterFrontPath.Outcome.FRONT, path, false, rest, closed.census());
        return goalsRun.reachable(plan, terrain, goalsRun::unavailable) ? Optional.of(plan) : Optional.empty();
    }
}
