package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.Parallel;
import com.hunterbuddy.behavior.nodes.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RestartPolicy;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.trees.FlyToTree;

public final class HunterTrailFlightTree {
    private HunterTrailFlightTree() {}

    public static Node build(HunterRoute route) {
        return new Timeout(Integer.MAX_VALUE, new ReactiveSelector("trail-flight",
            new Guard(new Condition("native-mode", sensors -> route.nativeMode()), branch(route, true)),
            new Guard(new Condition("classic-mode", sensors -> route.classicMode()), branch(route, false))));
    }

    private static Node branch(HunterRoute route, boolean nativeMode) {
        return HunterRouteTree.fallback(nativeMode ? "native-mode" : "classic-mode",
            new Deferred(nativeMode ? "native-trail-flight" : "classic-trail-flight", () -> {
                FlightPlan plan = new FlightPlan(route.world::feet,
                    route.world::feet, false, route.world, route.baritone, route.outputs);
                plan.equipmentJournal = route.journal;
                plan.oneWay = true;
                if (route.dimension() == HunterDimension.OVERWORLD) plan.minimumCruiseY = route.settings.integer("overworld-cruise-y");
                route.flightPlan = plan;
                plan.cruiseThrough = true;
                plan.cruiseRounds = Integer.MAX_VALUE;
                Node flight = nativeMode ? HunterNativeTravelTree.build(plan, route.settings, () -> route.projectedTarget(plan), route.runtime::log, route.flightDistance)
                    : FlyToTree.build(plan);
                return new Timeout(Integer.MAX_VALUE, new Parallel("follow-flight", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
                    flight,
                    HunterRouteTree.fallback("OBSERVE_ROUTE", new HunterObserveRoute(route), new HunterNoteRouteFailure(route, "OBSERVE_ROUTE")),
                    HunterRouteTree.fallback("RETAIN_SKIPS", new HunterRetainSkipSquares(route), new HunterNoteRouteFailure(route, "RETAIN_SKIPS")),
                    HunterRouteTree.build(route),
                    HunterRouteTree.fallback("PICK_CHECK", new HunterPickCheckCandidate(route), new HunterNoteRouteFailure(route, "PICK_CHECK")),
                    HunterRouteTree.fallback("STEER", new HunterSteerFlight(route, plan), new HunterNoteRouteFailure(route, "STEER"))));
            }), new Sequence("flight-failed", new HunterNoteFlightFailure(route),
                new Selector("flight-failure-reaction", new Sequence("flight-cannot-take-off",
                    new Condition("still-on-ground-without-gliding", sensors -> sensors.onGround() && !sensors.gliding()
                        && route.flightPlan != null && route.flightPlan.takeoffFailure != null),
                    new HunterMarkTakeoffFailed(route)),
                    new Sequence("flight-inventory-full",
                    new Condition("no-free-inventory-slot", sensors -> route.noFreeInventorySlot()),
                    new HunterMarkResourcesExhausted(route, () -> "no free inventory slot")),
                    new Sequence("flight-resources-exhausted",
                        new Condition("flight-resources-exhausted", sensors -> route.flightResourcesExhausted()), new HunterRequestRegear(route)),
                    new HunterAbandonCurrentTarget(route))));
    }
}
