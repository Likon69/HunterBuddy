package com.hunterbuddy.behavior.trees.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.inventory.AfterEating;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flight.FlightEquipmentSwap;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.flight.SteadyFlight;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import java.util.Set;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.behavior.trees.logistics.LogisticsOperations;

public final class FlightEquipmentTree {
    private FlightEquipmentTree() {}

    public static Node wear(FlightPlan plan, boolean glider) {
        return LogisticsOperations.unless(glider ? "elytra budget equipped" : "chestplate held after landing",
            () -> glider ? !plan.renewalNeeded()
                : GliderSwap.isChestPiece(plan.world.client().player.getEquippedStack(EquipmentSlot.CHEST)),
            new Deferred(glider ? "choose-replacement-elytra" : "hold-chestplate", () -> {
                ItemStack chosen = glider ? plan.bestGlider() : chestplate(plan);
                if (chosen.isEmpty()) {
                    throw new OperationFailure(glider && plan.world.countMatching(GliderSwap::isGlider) > 0
                        ? FailureCode.BUDGET : FailureCode.MISSING_ITEM, "usable wearable missing for flight or landing");
                }
                ItemStack expected = chosen.copy();
                Node exchange = new Timeout(600, new Sequence("prepare-and-equip-flight-item",
                    EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(plan.world), stack -> ItemStack.areEqual(stack, expected),
                        8, plan.outputs, plan.equipmentJournal),
                    new WithLease(Set.of(Resource.SLOT, Resource.INTERACT), LeasePolicy.WAIT,
                        new FlightEquipmentSwap(expected, plan.world, plan.outputs))));
                return steady(plan, exchange);
            }));
    }

    public static Node rockets(FlightPlan plan) {
        return LogisticsOperations.unless("plain rocket hotbar ready", () -> plan.world.findSlot(Rockets::isPlain) >= 0
                || plan.returning && plan.nearDestination() && plan.world.client().player.isGliding(),
            new Deferred("prepare-plain-rockets", () -> steady(plan,
                EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(plan.world), Rockets::isPlain, 3, plan.outputs, plan.equipmentJournal))));
    }

    private static Node steady(FlightPlan plan, Node operation) {
        Node waiting = new AfterEating(operation);
        return plan.world.client().player.isGliding()
            ? new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new SteadyFlight(plan, waiting))
            : waiting;
    }

    private static ItemStack chestplate(FlightPlan plan) {
        ItemStack best = ItemStack.EMPTY;
        for (int i = 0; i < plan.world.client().player.getInventory().size(); i++) {
            ItemStack stack = plan.world.client().player.getInventory().getStack(i);
            if (GliderSwap.isChestPiece(stack) && stack.getCount() == 1 && !stack.willBreakNextUse()
                && (best.isEmpty() || FlightPlan.remaining(stack) > FlightPlan.remaining(best))) best = stack.copy();
        }
        return best;
    }
}
