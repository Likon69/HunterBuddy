package com.hunterbuddy.behavior.trees.logistics;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.farmer.LogisticsRoles;
import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.mc.logistics.LogisticsTransferReceipt;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.logistics.ReconcileLogisticsTransfer;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.inventory.TransferItems;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.item.ItemStack;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;

public final class LogisticsOperations {
    private LogisticsOperations() {}

    public static Node unless(String fact, BooleanSupplier present, Node operation) {
        return new Selector(fact, guard(fact, present), operation).propagateFailures();
    }

    public static Node guard(String fact, BooleanSupplier present) {
        return new Guard(new Condition(fact, sensors -> present.getAsBoolean()), new Succeed());
    }

    public static Node prepare(LogisticsContext logistics, Predicate<ItemStack> filter, int slot) {
        return new Deferred("prepare-slot-" + slot, () ->
            EquipmentTree.prepareHeld(logistics.layout, filter, slot, logistics.outputs, logistics.mission));
    }

    public static Node open(LogisticsContext logistics, String role, boolean inShulker) {
        return new Deferred("open-" + (inShulker ? role : "ender-chest"), () -> new Sequence("container-verified",
            ContainerTree.open(inShulker ? logistics.facts.shulker() : logistics.facts.chest(),
                logistics.world, logistics.outputs, logistics.mission),
            new ReconcileLogisticsTransfer(logistics, role, inShulker),
            new InventoryMilestone("tracked-container-evidence", ctx -> {
                String equipment = inShulker ? role : LogisticsRoles.CHEST;
                if (!logistics.placed(equipment)) throw new IllegalStateException("opened equipment is not tracked and present");
                if (!inShulker) LogisticsTransferReceipt.observeEnderChest(ctx, logistics);
                logistics.equipment(equipment).milestone(ctx, "opened");
            })));
    }

    public static Node transfer(LogisticsContext logistics, String role, boolean inShulker, String purpose,
                                Supplier<InventoryTransaction> transaction) {
        LogisticsTransferReceipt receipt = new LogisticsTransferReceipt(logistics, role, inShulker, purpose);
        return new Timeout(120, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
            new TransferItems(logistics.outputs.inventory(), transaction, null, logistics.mission,
                role + " " + purpose, receipt::before, receipt::confirmed)));
    }

    public static Node pendingTransfer(LogisticsContext logistics) {
        return unless("no transfer to reconcile", () -> !logistics.facts.transfer.pending,
            new Deferred("open-interrupted-transfer-container", () -> new Sequence("resume-transfer-evidence",
                ContainerTree.close(logistics.outputs),
                open(logistics, logistics.facts.transfer.role, logistics.facts.transfer.container.equals("shulker")),
                ContainerTree.close(logistics.outputs))));
    }
}
