package com.hunterbuddy.behavior.nodes.logistics;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.LogisticsRoles;
import com.hunterbuddy.behavior.farmer.TransferFacts;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.mc.logistics.LogisticsInventory;
import com.hunterbuddy.behavior.mc.logistics.LogisticsTransferReceipt;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import java.util.List;
import net.minecraft.item.ItemStack;

public final class ReconcileLogisticsTransfer extends Node {
    private final LogisticsContext logistics;
    private final String role;
    private final boolean inShulker;

    public ReconcileLogisticsTransfer(LogisticsContext logistics, String role, boolean inShulker) {
        super("reconcile-transfer-" + role);
        this.logistics = logistics;
        this.role = role;
        this.inShulker = inShulker;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        TransferFacts transfer = logistics.facts.transfer;
        List<ItemStack> actual = logistics.outputs.inventory().containerContents();
        if (!transfer.pending) {
            if (inShulker && !ShulkerSignature.decode(logistics.cycle(role).signature, logistics.world).matchesContents(actual)) {
                throw new OperationFailure(FailureCode.MISSION_STOP, "shulker content changed without a transfer intent");
            }
            String expected = logistics.facts.enderContents;
            if (!inShulker && !expected.isEmpty()
                && !LogisticsInventory.equal(LogisticsInventory.decode(expected, 27, logistics.world), actual)) {
                throw new OperationFailure(FailureCode.MISSION_STOP, "ender chest changed without a transfer intent");
            }
            return Success.INSTANCE;
        }
        String container = inShulker ? "shulker" : LogisticsRoles.CHEST;
        if (!transfer.container.equals(container) || !transfer.role.equals(role)) {
            throw new IllegalStateException("pending transfer belongs to another container or shulker role");
        }
        List<ItemStack> beforePlayer = LogisticsInventory.decode(transfer.player, 36, logistics.world);
        List<ItemStack> beforeContainer = LogisticsInventory.decode(transfer.contents, 27, logistics.world);
        List<ItemStack> player = LogisticsInventory.player(logistics.world);
        if (LogisticsInventory.playerUnchanged(beforePlayer, player) && LogisticsInventory.equal(beforeContainer, actual)) {
            transfer.pending = false;
            logistics.save(ctx, "transfer not applied: container unchanged and player totals conserved allowing meals");
            return Success.INSTANCE;
        }
        ItemStack stack = LogisticsInventory.decode(transfer.stack, 1, logistics.world).getFirst();
        if (!LogisticsInventory.authorizedTransfer(beforePlayer, beforeContainer, player, actual, stack, transfer.deposit)) {
            throw new OperationFailure(FailureCode.MISSION_STOP, "pending transfer fails exact item, component, direction and conservation checks");
        }
        LogisticsTransferReceipt.accept(ctx, logistics);
        return Success.INSTANCE;
    }
}
