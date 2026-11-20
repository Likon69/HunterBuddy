package com.hunterbuddy.behavior.trees.base;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.farmer.LogisticsRoles;
import com.hunterbuddy.behavior.farmer.TransferPurposes;
import com.hunterbuddy.behavior.mc.base.BaseVisitContext;
import com.hunterbuddy.behavior.mc.logistics.LogisticsInventory;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.logistics.RepeatShulkerCycle;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;
import com.hunterbuddy.behavior.trees.logistics.LogisticsOperations;
import com.hunterbuddy.behavior.trees.logistics.MaterialWorkTree;
import com.hunterbuddy.behavior.trees.logistics.ShulkerCycleTree;

public final class BasePackTree {
    private BasePackTree() {}

    public static Node resumeMaterial(BaseVisitContext visit) {
        return LogisticsOperations.unless("no interrupted base material shulker",
            () -> visit.logistics.facts.material.signature.isEmpty() || visit.logistics.stored(LogisticsRoles.MATERIAL),
            ShulkerCycleTree.build(visit.logistics, LogisticsRoles.MATERIAL, () -> MaterialWorkTree.build(visit.logistics, LogisticsRoles.MATERIAL)));
    }

    public static Node build(BaseVisitContext visit) {
        return new Sequence("pack-returned-material-and-return-miscellaneous",
            LogisticsOperations.unless("no loose accepted material",
                () -> visit.logistics.world.countMatching(LogisticsInventory.accepted(visit.logistics.profile)) == 0,
                cycle(visit)),
            LogisticsOperations.unless("no loose miscellaneous items", () -> miscellaneous(visit) == 0,
                new RepeatUntil("loose-miscellaneous-items-returned", () -> miscellaneous(visit) == 0, 72,
                    new Sequence("return-one-miscellaneous-stack",
                        BaseOperations.open(visit, () -> visit.position(visit.facts.returns)),
                        BaseOperations.transfer(visit, () -> visit.position(visit.facts.returns), TransferPurposes.RETURN_LOOSE_MISCELLANEOUS,
                            () -> visit.logistics.outputs.inventory().firstDeposit(
                                LogisticsInventory.miscellaneous(visit.logistics.profile), FailureCode.MISSION_STOP))))),
            ContainerTree.close(visit.logistics.outputs),
            new InventoryMilestone("returned-items-packed-confirmed", ctx -> {
                if (visit.logistics.world.countMatching(LogisticsInventory.accepted(visit.logistics.profile)) > 0) {
                    throw new OperationFailure(FailureCode.MISSION_STOP, "base has no empty material shulker for the returned items: "
                        + visit.logistics.facts.material.unavailable);
                }
                visit.save(ctx, "returned material packed and miscellaneous items returned by confirmed transfers");
            }));
    }

    private static int miscellaneous(BaseVisitContext visit) {
        return visit.logistics.world.countMatching(LogisticsInventory.miscellaneous(visit.logistics.profile));
    }

    private static Node cycle(BaseVisitContext visit) {
        return new RepeatShulkerCycle(visit.logistics, LogisticsRoles.MATERIAL, new Sequence("pack-with-empty-shulker-supply",
            BaseOperations.ender(visit),
            new InventoryMilestone("retry-packing-with-observed-stock", ctx -> {
                if (visit.logistics.cycle(LogisticsRoles.MATERIAL).signature.isEmpty()) {
                    visit.logistics.cycle(LogisticsRoles.MATERIAL).unavailable = "";
                }
            }),
            LogisticsOperations.unless("packing shulker capacity available", () -> capacity(visit),
                BaseEmptyShulkersTree.loadOne(visit)),
            ShulkerCycleTree.build(visit.logistics, LogisticsRoles.MATERIAL, () -> MaterialWorkTree.build(visit.logistics, LogisticsRoles.MATERIAL))));
    }

    private static boolean capacity(BaseVisitContext visit) {
        List<ItemStack> carried = new ArrayList<>(LogisticsInventory.player(visit.logistics.world));
        carried.add(visit.logistics.world.client().player.getOffHandStack());
        for (int i = 0; i < visit.enderContents().size(); i++) {
            ItemStack stack = visit.enderContents().get(i);
            if (!ShulkerSignature.isShulker(stack) || visit.roleSlot(i, LogisticsRoles.RESERVE) || visit.roleSlot(i, LogisticsRoles.MISCELLANEOUS)) continue;
            ShulkerSignature signature = ShulkerSignature.of(stack, visit.logistics.world);
            if (signature.empty() || LogisticsInventory.pure(signature, visit.logistics.profile) && signature.contents().stream()
                .anyMatch(destination -> destination.isEmpty() || destination.getCount() < destination.getMaxCount()
                    && carried.stream().anyMatch(item -> LogisticsInventory.accepted(visit.logistics.profile).test(item)
                        && ItemStack.areItemsAndComponentsEqual(item, destination)))) return true;
        }
        return false;
    }
}
