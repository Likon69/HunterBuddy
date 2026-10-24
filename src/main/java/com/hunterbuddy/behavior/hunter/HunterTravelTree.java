package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.trees.FlyToTree;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTravelTree {
    private static final int NETHER_ROOF_Y = 128;

    private HunterTravelTree() {}

    public static boolean nativeMode(HunterRoute route) {
        return route.world.available() && HunterDimension.hasCeiling(route.world) && route.world.feet().getY() < NETHER_ROOF_Y;
    }

    public static Node landing(HunterRoute route, Supplier<BlockPos> target) {
        return new Timeout(Integer.MAX_VALUE, new Deferred("hunter-select-flight-backend", () -> {
            FlightPlan plan = plan(route, target);
            return new Timeout(Integer.MAX_VALUE, nativeMode(route)
                ? HunterNativeTravelTree.landing(course(route, plan))
                : FlyToTree.build(plan));
        }));
    }

    static Node airborne(HunterRoute route, HunterAirApproach approach) {
        return new Timeout(Integer.MAX_VALUE, new Deferred("hunter-select-flight-backend", () -> {
            FlightPlan plan = plan(route, approach::destination);
            plan.cruiseThrough = true;
            plan.observer = ctx -> {
                approach.aim(ctx.sensors());
                plan.destination = approach.destination();
            };
            return new Timeout(Integer.MAX_VALUE, nativeMode(route)
                ? HunterNativeTravelTree.airborne(course(route, plan))
                : FlyToTree.build(plan));
        }));
    }

    private static HunterNativeCourse course(HunterRoute route, FlightPlan plan) {
        return new HunterNativeCourse(plan, route.settings, () -> plan.destination, route.runtime::log, route.flightDistance);
    }

    private static FlightPlan plan(HunterRoute route, Supplier<BlockPos> target) {
        FlightPlan plan = new FlightPlan(target, route.world::feet, false, route.world, route.baritone, route.outputs);
        plan.equipmentJournal = route.journal;
        plan.oneWay = true;
        return plan;
    }
}
