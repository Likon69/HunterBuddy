package com.hunterbuddy.behavior.trees;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.AfterEating;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.FlightEquipmentSwap;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SteadyFlight;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import java.util.Set;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

public final class FlightEquipmentTree {
    private static final int CHESTPLATE_SLOT = 7;

    private FlightEquipmentTree() {}

    public static Node wear(FlightPlan plan, boolean glider) {
        Node worn = wearItem(plan, glider);
        return glider && plan.pilotClaimHeld ? new Sequence("wear-glider-and-hold-chestplate", worn, holdChestplate(plan)) : worn;
    }

    private static Node wearItem(FlightPlan plan, boolean glider) {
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
                    EquipmentTree.prepareHeld(new InventoryLayout(plan.world), stack -> ItemStack.areEqual(stack, expected),
                        8, plan.outputs, plan.equipmentJournal),
                    new WithLease(Set.of(Resource.SLOT, Resource.INTERACT), LeasePolicy.WAIT,
                        new FlightEquipmentSwap(expected, plan.world, plan.outputs))));
                return steady(plan, exchange);
            }));
    }

    private static Node holdChestplate(FlightPlan plan) {
        return LogisticsOperations.unless("chestplate held or none carried", () -> chestplateReady(plan),
            new Deferred("hold-spare-chestplate", () -> steady(plan,
                EquipmentTree.prepareHeld(new InventoryLayout(plan.world), FlightEquipmentTree::wearableChestplate, CHESTPLATE_SLOT, plan.outputs, plan.equipmentJournal))));
    }

    private static boolean chestplateReady(FlightPlan plan) {
        return wearableChestplate(plan.world.client().player.getInventory().getStack(CHESTPLATE_SLOT)) || plan.world.countMatching(FlightEquipmentTree::wearableChestplate) == 0;
    }

    private static boolean wearableChestplate(ItemStack stack) { return GliderSwap.isChestPiece(stack) && !stack.willBreakNextUse(); }

    public static Node rockets(FlightPlan plan) {
        return LogisticsOperations.unless("plain rocket hotbar ready", () -> plan.world.findSlot(Rockets::isPlain) >= 0
                || plan.returning && plan.nearDestination() && plan.world.client().player.isGliding(),
            new Deferred("prepare-plain-rockets", () -> steady(plan,
                EquipmentTree.prepareHeld(new InventoryLayout(plan.world), Rockets::isPlain, 3, plan.outputs, plan.equipmentJournal))));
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
