package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.FlightScope;
import com.hunterbuddy.behavior.nodes.RedeployGlide;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import com.hunterbuddy.behavior.trees.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.FlightTakeoffTree;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterAirDropTree {
    private HunterAirDropTree() {}

    static Node exchange(HunterRoute route, HunterDropFlight drop, boolean glider, Predicate<Sensors> ready) {
        return new Timeout(600, new Sequence(glider ? "equip-elytra-for-redeployment" : "equip-chestplate-for-drop",
            EquipmentTree.prepareHeld(new InventoryLayout(route.world), stack -> HunterSwapAirEquipment.wearable(stack, glider),
                glider ? 8 : 7, route.outputs, route.journal),
            new Timeout(100, new WithLease(Set.of(Resource.MOVEMENT, Resource.SLOT, Resource.INTERACT), LeasePolicy.WAIT,
                new HunterSwapAirEquipment(route, drop, glider, ready)))));
    }

    static boolean needsRecovery(HunterDropFlight drop, Sensors sensors, BlockPos anchor, BlockPos stand) {
        return drop.cut != null && sensors.dimensionKey().equals(drop.dimension) && !sensors.gliding()
            && !HunterAirDrop.onCell(sensors, anchor) && !HunterAirDrop.onCell(sensors, stand == null ? null : stand.down());
    }

    static Node recover(HunterRoute route, HunterDropFlight drop, Supplier<BlockPos> anchor, Supplier<BlockPos> stand) {
        return new Timeout(2400, new Selector("air-drop-recovery-first",
            new Condition("no-unsafe-drop-to-recover", sensors -> !needsRecovery(drop, sensors, anchor.get(), stand.get())),
            new Sequence("elytra-then-redeploy-before-any-fallback", exchange(route, drop, true, sensors -> true),
                new Timeout(200, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
                    new RedeployGlide(route.world, route.outputs))),
                new Selector("gliding-or-take-off-immediately", new Condition("gliding-restored", Sensors::gliding), takeoff(route)))));
    }

    static Node takeoff(HunterRoute route) {
        return new Deferred("air-drop-takeoff", () -> {
            FlightPlan plan = new FlightPlan(route.world::feet, route.world::feet, false, route.world, route.baritone, route.outputs);
            plan.equipmentJournal = route.journal;
            plan.oneWay = true;
            plan.cruiseThrough = true;
            return FlightScope.unmeasured(plan, new Timeout(1800, new Sequence("launch-after-missed-drop",
                FlightEquipmentTree.wear(plan, true), FlightEquipmentTree.rockets(plan), FlightTakeoffTree.build(plan))));
        });
    }
}
