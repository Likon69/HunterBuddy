package com.hunterbuddy.behavior.trees.logistics;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.farmer.TransferPurposes;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;

public final class DepositLogisticsTree {
    private DepositLogisticsTree() {}

    public static Node build(LogisticsContext logistics, String role, Predicate<ItemStack> filter) {
        return new Sequence("deposit-" + role,
            LogisticsOperations.open(logistics, role, true), MoveLogisticsOffhandTree.build(logistics, role, filter),
            LogisticsOperations.open(logistics, role, true),
            new RepeatUntil("transfers-confirmed-" + role,
                () -> !logistics.outputs.inventory().hasMatchingItem(filter)
                    || !logistics.outputs.inventory().containerCapacity(filter), 72,
                LogisticsOperations.transfer(logistics, role, true, TransferPurposes.WORK,
                    () -> logistics.outputs.inventory().firstDeposit(filter))));
    }
}
