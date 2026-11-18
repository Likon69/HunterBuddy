package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.trees.FlyToTree;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTravelTree {
    private static final int NETHER_ROOF_Y = 128;

    private HunterTravelTree() {}

    public static boolean nativeMode(HunterRoute route) {
        return route.player.underCeiling() && route.player.feet().getY() < NETHER_ROOF_Y
            || route.dimension() == HunterDimension.OVERWORLD && route.baritone.elytraAvailable();
    }

    static Node airborne(HunterRoute route, HunterAirApproach approach) {
        return new Timeout(Integer.MAX_VALUE, new Deferred("hunter-select-flight-backend", () -> {
            if (route.search.dataUnavailable() && nativeMode(route)) {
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
            HunterRoute route = check.route;
            if (route.search.dataUnavailable() && nativeMode(route)) {
                return new Fail(FailureCode.REFUSED, "data search refuses the native course: Baritone chooses its own path");
            }
            FlightPlan plan = airbornePlan(route, leg.approach());
            HunterNativeCourse course = course(route, plan);
            Condition local = new Condition("local-crossing-approach", sensors -> course.launched || !check.aim.first()
                || !nativeMode(route) || leg.approach().distance(sensors) <= route.settings.decimal("native-arrival-distance"));
            return new Timeout(ticks, new ReactiveSelector("native-to-local-crossing-flight",
                new Guard(local, new Sequence("take-over-final-crossing-approach",
                    new HunterHandOffToAirApproach(check, leg, course), FlyToTree.build(plan)))
                    .stayWhile(new Condition("keep-local-crossing-flight", sensors -> true)),
                new Guard(local.not(), HunterNativeTravelTree.airborne(course))));
        });
    }

    private static FlightPlan airbornePlan(HunterRoute route, HunterAirApproach approach) {
        FlightPlan plan = plan(route, approach::destination);
        plan.cruiseThrough = true;
        plan.observer = ctx -> {
            if (!approach.followLine(ctx.sensors())) return;
            approach.aim(ctx.sensors());
            plan.destination = approach.destination();
            route.noteGoal(route.search.active() ? HunterGoalSource.SEARCH : HunterGoalSource.BRANCH, plan.destination);
        };
        return plan;
    }

    private static HunterNativeCourse course(HunterRoute route, FlightPlan plan) {
        return new HunterNativeCourse(plan, route.settings, () -> plan.destination, route.runtime::log, route.flightDistance);
    }

    static Node portalLanding(HunterCheckContext check, Supplier<BlockPos> target) {
        return new Deferred("native-portal-landing", () -> {
            HunterRoute route = check.route;
            FlightPlan plan = plan(route, target);
            plan.observer = ctx -> route.noteGoal(HunterGoalSource.BRANCH, plan.destination);
            return HunterNativeTravelTree.portalLanding(course(route, plan), check);
        });
    }

    private static FlightPlan plan(HunterRoute route, Supplier<BlockPos> target) {
        FlightPlan plan = HunterTreeKit.flightPlan(route, target);
        plan.equipmentJournal = route.journal;
        plan.oneWay = true;
        return plan;
    }
}
