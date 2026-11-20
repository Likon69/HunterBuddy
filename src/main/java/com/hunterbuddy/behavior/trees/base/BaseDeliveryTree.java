package com.hunterbuddy.behavior.trees.base;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.farmer.LogisticsRoles;
import com.hunterbuddy.behavior.farmer.TransferPurposes;
import com.hunterbuddy.behavior.mc.base.BaseVisitContext;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;
import com.hunterbuddy.behavior.trees.logistics.LogisticsOperations;

public final class BaseDeliveryTree {
    private BaseDeliveryTree() {}

    public static Node build(BaseVisitContext visit) {
        return new Sequence("deliver-all-full-shulkers", BaseOperations.ender(visit),
            new RepeatUntil("no-full-shulker-to-deliver", () -> visit.fullSlot() < 0 && !visit.facts.cargoRole.equals(LogisticsRoles.DELIVERY), 27,
                new Sequence("deliver-one-confirmed-shulker",
                    LogisticsOperations.unless("delivery shulker carried", () -> visit.facts.cargoRole.equals(LogisticsRoles.DELIVERY),
                        new Deferred("take-identified-full-shulker", () -> {
                            ShulkerSignature signature = ShulkerSignature.of(
                                visit.enderContents().get(visit.fullSlot()), visit.logistics.world);
                            return BaseCargoTree.takeAt(visit, () -> visit.logistics.facts.chest(),
                                LogisticsRoles.DELIVERY, visit::fullSlot, signature::matches);
                        })),
                    BaseCargoTree.send(visit, () -> visit.position(visit.facts.delivery), TransferPurposes.DELIVER), BaseOperations.ender(visit))),
            new InventoryMilestone("deliveries-confirmed", ctx -> visit.save(ctx, "all full shulkers delivered")),
            ContainerTree.close(visit.logistics.outputs));
    }
}
