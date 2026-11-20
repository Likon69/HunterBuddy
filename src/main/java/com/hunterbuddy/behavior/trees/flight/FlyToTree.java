package com.hunterbuddy.behavior.trees.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.flight.Approach;
import com.hunterbuddy.behavior.nodes.flight.ConfirmFlightArrival;
import com.hunterbuddy.behavior.nodes.flight.Cruise;
import com.hunterbuddy.behavior.nodes.flight.FlightScope;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.flight.KeepFlying;
import com.hunterbuddy.behavior.nodes.flight.Landing;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.TaskScope;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.flight.Touchdown;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.trees.logistics.LogisticsOperations;

public final class FlyToTree {
    private FlyToTree() {}

    public static Node build(BlockPos destination, WorldReader world, BaritoneBridge baritone, Outputs outputs) {
        return build(() -> destination, world::feet, false, world, baritone, outputs);
    }

    public static Node build(Supplier<BlockPos> destination, Supplier<BlockPos> home, boolean returning,
                             WorldReader world, BaritoneBridge baritone, Outputs outputs) {
        FlightPlan plan = new FlightPlan(destination, home, returning, world, baritone, outputs);
        return build(plan);
    }

    public static Node build(FlightPlan plan) {
        Node attempt = LogisticsOperations.unless("destination already reached", plan::atDestination, flight(plan));
        Node journey = new Retry(3, 0, attempt).on(FailureCode.NO_OPTION, FailureCode.UNREACHABLE,
            FailureCode.NOT_CONFIRMED, FailureCode.NO_PROGRESS);
        return new TaskScope(new FlightScope(plan, new Sequence("fly-to-destination",
            journey, FlightEquipmentTree.wear(plan, false))));
    }

    private static Node flight(FlightPlan plan) {
        return new Sequence("prepare-takeoff-cruise-land",
            new InventoryMilestone("new-flight-attempt", ctx -> {
                plan.takeoffFailure = null;
                plan.improvedAt = ctx.tick();
                plan.bestDistance = Double.POSITIVE_INFINITY;
            }),
            FlightEquipmentTree.wear(plan, true), FlightEquipmentTree.rockets(plan), FlightTakeoffTree.build(plan),
            cruise(plan), FlightEquipmentTree.wear(plan, true), landing(plan),
            new Timeout(100, new ConfirmFlightArrival(plan)));
    }

    private static Node cruise(FlightPlan plan) {
        return new RepeatUntil("cruise-until-approach-range", plan::nearDestination, plan.cruiseRounds,
            new Sequence("flight-and-equipment-maintenance", FlightEquipmentTree.wear(plan, true),
                FlightEquipmentTree.rockets(plan), FlightTakeoffTree.build(plan),
                new Timeout(72000, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK, Resource.ROCKETS),
                    LeasePolicy.WAIT, new Cruise(plan)))));
    }

    public static Node land(FlightPlan plan) {
        return landing(plan);
    }

    private static Node landing(FlightPlan plan) {
        return new Landing(new Sequence("approach-and-land-without-rockets",
            new Timeout(3600, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new Approach(plan))),
            new Selector("landing-with-KeepFlying-fallback",
                new Timeout(400, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new Touchdown(plan))),
                new Timeout(2400, new KeepFlying(plan.world, plan.baritone, plan.outputs, () -> plan.landing, point -> plan.landing = point)))));
    }
}
