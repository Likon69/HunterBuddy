package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.trees.FlyToTree;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTravel {
    private HunterTravel() {}

    public static boolean nativeMode(HunterRoute route) {
        return route.world.available() && route.world.identity().dimensionKey().equals("minecraft:the_nether") && route.world.feet().getY() < 128;
    }

    public static Node build(HunterRoute route, Supplier<BlockPos> target, boolean returning) {
        return new Deferred("hunter-select-flight-backend", () -> {
            if (!nativeMode(route)) return FlyToTree.build(target, () -> route.home, returning, route.world, route.baritone, route.outputs);
            FlightPlan plan = new FlightPlan(target, () -> route.home, returning, route.world, route.baritone, route.outputs);
            return new HunterNativeTravel(plan, route.settings, () -> plan.destination, route.runtime::log, route.flightDistance);
        });
    }
}
