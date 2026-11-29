package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterHandOffToAirApproach;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.flight.takeoff.HunterPortalPlatformTakeoff;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.flight.FlyToTree;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTravelTree {
    private static final int NETHER_ROOF_Y = 128;

    private HunterTravelTree() {}

    public static boolean nativeMode(HunterRoute route) { return nativeMode(route.player(), route.session(), route.baritone()); }

    public static boolean nativeMode(HunterPlayerView player, HunterRouteSession session, BaritoneBridge baritone) {
        return player.underCeiling() && player.feet().getY() < NETHER_ROOF_Y
            || session.dimension() == HunterDimension.OVERWORLD && baritone.elytraAvailable();
        }


    public static Node airborne(HunterRoute route, HunterAirApproach approach) {
        return new Timeout(Integer.MAX_VALUE, new Deferred("hunter-select-flight-backend", () -> {
            if (route.search().dataUnavailable() && nativeMode(route)) {
                return new Fail(FailureCode.REFUSED, "data search refuses the native course: Baritone chooses its own path");
            }
            FlightPlan plan = airbornePlan(route, approach);
            return new Timeout(Integer.MAX_VALUE, nativeMode(route)
                ? HunterNativeTravelTree.airborne(course(route, plan))
                : FlyToTree.build(plan));
        }));
    }

    static Node crossingAirborne(HunterCheckContext check, HunterAirLeg leg, int ticks) {
        return new Deferred("crossing-air-flight-handoff", () -> {
            HunterRoute route = check.route();
            if (route.search().dataUnavailable() && nativeMode(route)) {
                return new Fail(FailureCode.REFUSED, "data search refuses the native course: Baritone chooses its own path");
            }
            FlightPlan plan = airbornePlan(route, leg.approach());
            HunterNativeCourse course = course(route, plan);
            Condition local = new Condition("local-crossing-approach", sensors -> course.flightState().launched() || !check.aim().first()
                || !nativeMode(route) || leg.approach().distance(sensors) <= route.settings().decimal("native-arrival-distance"));
            return new Timeout(ticks, nativeToLocalCrossingFlight(local, check, leg, course, plan));
        });
    }

    private static FlightPlan airbornePlan(HunterRoute route, HunterAirApproach approach) {
        FlightPlan plan = plan(route, approach::destination);
        plan.course().continueCruising();
        plan.pilot().observeWith(ctx -> {
            if (!approach.followLine(ctx.sensors())) return;
            approach.aim(ctx.sensors());
            plan.course().followDestination(approach.destination());
            route.movement().noteGoal(route.search().active() ? HunterGoalSource.SEARCH : HunterGoalSource.BRANCH, plan.course().destination());
        });
        return plan;
    }

    private static HunterNativeCourse course(HunterRoute route, FlightPlan plan) {
        return new HunterNativeCourse(plan, route.settings(), () -> plan.course().destination(), route.runtime()::log, route.flightDistance(),
            () -> route.crossingRun().flightHeld(route.session().dimension()), route.crossingRun().ascentShaft()::contains,
            route.lava()::onEscapePlatform, portalTakeoff(route, plan));
    }

    public static HunterPortalPlatformTakeoff portalTakeoff(HunterRoute route, FlightPlan plan) {
        return new HunterPortalPlatformTakeoff(plan, () -> HunterDimension.from(route.player().dimensionKey()), route.ownPortals().platforms(), route.runtime()::log);
    }

    public static Node portalLanding(HunterCheckContext check, Supplier<BlockPos> target) {
        return new Deferred("native-portal-landing", () -> {
            HunterRoute route = check.route();
            FlightPlan plan = plan(route, target);
            plan.pilot().observeWith(ctx -> route.movement().noteGoal(HunterGoalSource.BRANCH, plan.course().destination()));
            return HunterNativeTravelTree.portalLanding(course(route, plan), check);
        });
    }

    public static Node supportLanding(HunterCheckContext check) {
        return new Deferred("native-frame-support-landing", () -> {
            HunterRoute route = check.route();
            FlightPlan plan = plan(route, () -> check.platform().cell().up());
            return HunterNativeTravelTree.supportLanding(course(route, plan), check);
        });
    }

    private static FlightPlan plan(HunterRoute route, Supplier<BlockPos> target) {
        FlightPlan plan = HunterTreeKit.flightPlan(route, target);
        plan.pilot().useEquipmentJournal(route.journal());
        return plan;
    }

    private static ReactiveSelector nativeToLocalCrossingFlight(Condition local, HunterCheckContext check, HunterAirLeg leg, HunterNativeCourse course, FlightPlan plan) {
        return new ReactiveSelector("native-to-local-crossing-flight",
                new Guard(local, new Sequence("take-over-final-crossing-approach",
                    new HunterHandOffToAirApproach(check, leg, course), FlyToTree.build(plan)))
                    .stayWhile(new Condition("keep-local-crossing-flight", sensors -> true)),
                new Guard(local.not(), HunterNativeTravelTree.airborne(course)));
    }
}
