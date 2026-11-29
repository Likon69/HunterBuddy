package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flight.FlightScope;
import com.hunterbuddy.behavior.nodes.flight.RedeployGlide;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.behavior.trees.flight.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.flight.FlightTakeoffTree;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterAirDropTree {
    private static final int RECOVERY_TICKS = 2400;
    private static final int EXCHANGE_TICKS = 600;
    private static final int SWAP_TICKS = 100;
    private static final int REDEPLOY_TICKS = 200;
    private static final int TAKEOFF_TICKS = 1800;

    private HunterAirDropTree() {}

    public static Node equipElytra(HunterRoute route, HunterDropFlight drop, String by) {
        return exchange(route, drop, HunterAirEquipment.ELYTRA, sensors -> true, false, sensors -> true, by);
    }

    static Node equipChestplate(HunterRoute route, HunterDropFlight drop, Predicate<Sensors> ready, boolean crossing, Predicate<Sensors> safe, String by) {
        return exchange(route, drop, HunterAirEquipment.CHESTPLATE, ready, crossing, safe, by);
    }

    private static Node exchange(HunterRoute route, HunterDropFlight drop, HunterAirEquipment equipment, Predicate<Sensors> ready, boolean crossing, Predicate<Sensors> safe, String by) {
        return new Timeout(EXCHANGE_TICKS, new Sequence(equipment.treeName,
            HunterTreeKit.heldGlide(route, EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()), equipment::wearable, equipment.slot,
                route.outputs(), route.journal())),
            new Timeout(SWAP_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.SLOT, Resource.INTERACT), LeasePolicy.WAIT,
                new HunterSwapAirEquipment(route, drop, equipment, ready, crossing, safe, by)))));
    }

    static boolean needsRecovery(HunterDropFlight drop, Sensors sensors, BlockPos anchor, BlockPos stand) {
        return drop.cut() != null && sensors.dimensionKey().equals(drop.dimension()) && !sensors.gliding()
            && !HunterAnchorSupport.onCell(sensors, anchor) && !HunterAnchorSupport.onCell(sensors, stand == null ? null : stand.down());
    }

    public static Node recover(HunterRoute route, HunterDropFlight drop, Supplier<BlockPos> anchor, Supplier<BlockPos> stand) {
        Predicate<Sensors> nothingToRecover = sensors -> !needsRecovery(drop, sensors, anchor.get(), stand.get());
        return new Timeout(RECOVERY_TICKS, new Selector("air-drop-recovery-first",
            new Condition("no-unsafe-drop-to-recover", nothingToRecover),
            new Sequence("elytra-then-redeploy-before-any-fallback", equipElytra(route, drop, "air-drop-recovery-first"), redeployGlide(route), glidingOrTakeoff(route))));
    }

    public static Node restoreElytraFlight(HunterRoute route, HunterDropFlight drop) {
        return new Selector("elytra-worn-or-restored-for-flight", new Condition("elytra-worn", sensors -> route.world().elytraEquipped()),
            new Timeout(RECOVERY_TICKS, new Sequence("equip-elytra-then-take-off", equipElytra(route, drop, "elytra-worn-or-restored-for-flight"), redeployGlide(route), glidingOrTakeoff(route))));
    }

    private static Node glidingOrTakeoff(HunterRoute route) {
        return new Selector("gliding-or-take-off-immediately", new Condition("gliding-restored", Sensors::gliding), takeoff(route));
    }

    public static Node redeployGlide(HunterRoute route) {
        return new Timeout(REDEPLOY_TICKS, new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
            new RedeployGlide(route.world(), route.outputs())));
    }

    public static Node takeoff(HunterRoute route) {
        return new Deferred("air-drop-takeoff", () -> {
            if (HunterTravelTree.nativeMode(route)) return new Succeed();
            FlightPlan plan = HunterTreeKit.flightPlan(route, route.world()::feet);
            plan.pilot().useEquipmentJournal(route.journal());
            plan.course().continueCruising();
            return FlightScope.unmeasured(plan, new Timeout(TAKEOFF_TICKS, new Sequence("launch-after-missed-drop",
                FlightEquipmentTree.wear(plan, true, "launch-after-missed-drop"), FlightEquipmentTree.rockets(plan), FlightTakeoffTree.build(plan))));
        });
    }
}
