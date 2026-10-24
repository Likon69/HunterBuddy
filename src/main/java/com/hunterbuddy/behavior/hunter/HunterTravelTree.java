package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.trees.FlyToTree;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTravelTree {
    private HunterTravelTree() {}

    public static boolean nativeMode(HunterRoute route) {
        return route.world.available() && route.world.identity().dimensionKey().equals("minecraft:the_nether") && route.world.feet().getY() < 128;
    }

    public static Node build(HunterRoute route, Supplier<BlockPos> target, boolean airArrival) {
        if (airArrival) {
            HunterAirApproach approach = new HunterAirApproach(route, target);
            return new Timeout(Integer.MAX_VALUE, new Sequence("initialize-air-approach", new HunterAimAirApproach(approach), airborne(route, approach)));
        }
        return backend(route, target, null);
    }

    static Node airborne(HunterRoute route, HunterAirApproach approach) {
        return backend(route, approach::destination, approach);
    }

    private static Node backend(HunterRoute route, Supplier<BlockPos> target, HunterAirApproach approach) {
        return new Timeout(Integer.MAX_VALUE, new Deferred("hunter-select-flight-backend", () -> {
            FlightPlan plan = new FlightPlan(target, route.world::feet, false, route.world, route.baritone, route.outputs);
            plan.equipmentJournal = route.journal;
            plan.oneWay = true;
            plan.cruiseThrough = approach != null;
            if (approach != null) plan.observer = ctx -> {
                approach.aim(ctx.sensors());
                plan.destination = approach.destination();
            };
            return new Timeout(Integer.MAX_VALUE, nativeMode(route)
                ? HunterNativeTravelTree.build(plan, route.settings, () -> plan.destination, route.runtime::log, route.flightDistance, approach != null)
                : FlyToTree.build(plan));
        }));
    }
}
