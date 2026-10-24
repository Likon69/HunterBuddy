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
import java.util.function.Function;

public final class HunterTrailFlightTree {
    private HunterTrailFlightTree() {}

    public static Node build(HunterRoute route) {
        return new Timeout(Integer.MAX_VALUE, new ReactiveSelector("trail-flight",
            new Guard(new Condition("native-mode", sensors -> route.nativeMode()), nativeBranch(route)),
            new Guard(new Condition("classic-mode", sensors -> route.classicMode()), classicBranch(route))));
    }

    private static Node nativeBranch(HunterRoute route) {
        return branch(route, "native-mode", "native-trail-flight", plan -> nativeFlight(route, plan));
    }

    private static Node nativeFlight(HunterRoute route, FlightPlan plan) {
        HunterFlightCarrot carrot = new HunterFlightCarrot(route);
        plan.observer = ctx -> carrot.observe(ctx.sensors(), plan);
        return HunterNativeTravelTree.landing(
            new HunterNativeCourse(plan, route.settings, carrot::desired, route.runtime::log, route.flightDistance));
    }

    private static Node classicBranch(HunterRoute route) {
        return branch(route, "classic-mode", "classic-trail-flight", FlyToTree::build);
    }

    private static Node branch(HunterRoute route, String label, String flightName, Function<FlightPlan, Node> flightOf) {
        return HunterTreeKit.fallback(label, new Deferred(flightName, () -> {
            FlightPlan plan = trailPlan(route);
            return new Timeout(Integer.MAX_VALUE, new Parallel("follow-flight", ParallelPolicy.MAIN, RestartPolicy.restart(Integer.MAX_VALUE),
                flightOf.apply(plan),
                HunterTreeKit.fallback("OBSERVE_ROUTE", new HunterObserveRoute(route), new HunterNoteRouteFailure(route, "OBSERVE_ROUTE")),
                HunterTreeKit.fallback("RETAIN_SKIPS", new HunterRetainSkipSquares(route), new HunterNoteRouteFailure(route, "RETAIN_SKIPS")),
                HunterRouteTree.build(route),
                HunterTreeKit.fallback("STEER", new HunterSteerFlight(route, plan), new HunterNoteRouteFailure(route, "STEER"))));
        }), failureReaction(route, new HunterAbandonCurrentTarget(route)));
    }

    private static FlightPlan trailPlan(HunterRoute route) {
        FlightPlan plan = new FlightPlan(route.world::feet, route.world::feet, false, route.world, route.baritone, route.outputs);
        plan.equipmentJournal = route.journal;
        plan.oneWay = true;
        if (route.dimension() == HunterDimension.OVERWORLD) plan.minimumCruiseY = route.settings.integer("overworld-cruise-y");
        route.flightPlan = plan;
        plan.cruiseThrough = true;
        plan.cruiseRounds = Integer.MAX_VALUE;
        return plan;
    }

    static Node failureReaction(HunterRoute route, Node lastResort) {
        return new Sequence("flight-failed", new HunterNoteFlightFailure(route),
            new Selector("flight-failure-reaction", cannotTakeOff(route), inventoryFull(route), resourcesExhausted(route), lastResort));
    }

    private static Node cannotTakeOff(HunterRoute route) {
        return new Sequence("flight-cannot-take-off",
            new Condition("still-on-ground-without-gliding", sensors -> sensors.onGround() && !sensors.gliding()
                && route.flightPlan != null && route.flightPlan.takeoffFailure != null),
            new HunterMarkTakeoffFailed(route));
    }

    private static Node inventoryFull(HunterRoute route) {
        return new Sequence("flight-inventory-full", new Condition("no-free-inventory-slot", sensors -> route.noFreeInventorySlot()),
            new HunterMarkResourcesExhausted(route, () -> "no free inventory slot"));
    }

    private static Node resourcesExhausted(HunterRoute route) {
        return new Sequence("flight-resources-exhausted",
            new Condition("flight-resources-exhausted", sensors -> route.flightResourcesExhausted()), new HunterRequestRegear(route));
    }
}
