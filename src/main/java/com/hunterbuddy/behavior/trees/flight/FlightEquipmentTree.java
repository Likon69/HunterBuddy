package com.hunterbuddy.behavior.trees.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.GliderChoice;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.behavior.nodes.flow.TreeOperations;

public final class FlightEquipmentTree {
    private FlightEquipmentTree() {}

    public static Node wear(FlightPlan plan, boolean glider, String by) {
        return TreeOperations.unless(glider ? "elytra budget equipped" : "chestplate held after landing",
            () -> glider ? !plan.renewalNeeded()
                : GliderSwap.isChestPiece(plan.world().client().player.getItemBySlot(EquipmentSlot.CHEST)),
            new Deferred(glider ? "choose-replacement-elytra" : "hold-chestplate", () -> {
                GliderChoice choice = glider && plan.hotbarFirst() ? plan.gliderChoice() : null;
                ItemStack chosen = choice != null ? choice.slot() < 0 ? ItemStack.EMPTY : plan.world().client().player.getInventory().getItem(choice.slot()).copy()
                    : glider ? plan.bestGlider() : chestplate(plan);
                if (chosen.isEmpty()) {
                    throw new OperationFailure(glider && plan.world().countMatching(GliderSwap::isGlider) > 0
                        ? FailureCode.BUDGET : FailureCode.MISSING_ITEM, "usable wearable missing for flight or landing");
                }
                if (choice != null && !choice.fromHotbar()) ElytraChoiceLine.write(choice, plan.flightItemSlot());
                ItemStack expected = chosen.copy();
                Node exchange = new Timeout(600, new Sequence("prepare-and-equip-flight-item",
                    EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(plan.world()), stack -> ItemStack.matches(stack, expected),
                        plan.flightItemSlot(), plan.outputs(), plan.pilot().equipmentJournal()),
                    new WithLease(Set.of(Resource.SLOT, Resource.INTERACT), LeasePolicy.WAIT,
                        new FlightEquipmentSwap(expected, plan.world(), plan.outputs(), by))));
                return steady(plan, exchange);
            }));
    }

    public static Node rockets(FlightPlan plan) {
        return TreeOperations.unless("plain rocket hotbar ready", () -> plan.world().findSlot(Rockets::isPlain) >= 0
                || plan.course().returning() && plan.nearDestination() && plan.world().client().player.isFallFlying(),
            new Deferred("prepare-plain-rockets", () -> steady(plan,
                EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(plan.world()), Rockets::isPlain, 3, plan.outputs(), plan.pilot().equipmentJournal()))));
    }

    private static Node steady(FlightPlan plan, Node operation) {
        Node waiting = new AfterEating(operation);
        return plan.world().client().player.isFallFlying()
            ? new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new SteadyFlight(plan, waiting))
            : waiting;
    }

    private static ItemStack chestplate(FlightPlan plan) {
        ItemStack best = ItemStack.EMPTY;
        for (int i = 0; i < plan.world().client().player.getInventory().getContainerSize(); i++) {
            ItemStack stack = plan.world().client().player.getInventory().getItem(i);
            if (GliderSwap.isChestPiece(stack) && stack.getCount() == 1 && !stack.nextDamageWillBreak()
                && (best.isEmpty() || FlightPlan.remaining(stack) > FlightPlan.remaining(best))) best = stack.copy();
        }
        return best;
    }
}
