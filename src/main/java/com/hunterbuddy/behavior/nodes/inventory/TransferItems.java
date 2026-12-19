package com.hunterbuddy.behavior.nodes.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.progress.ProgressEvidence;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

public final class TransferItems extends Action {
    private final InventoryBridge inventory;
    private final Supplier<InventoryTransaction> transaction;
    private final Predicate<ItemStack> deposit;
    private final EquipmentJournal journal;
    private final String label;
    private InventoryBridge.Ticket ticket;
    private int transfers;
    private final BiConsumer<TickContext, InventoryTransaction> before;
    private final Consumer<TickContext> confirmed;

    public TransferItems(InventoryBridge inventory, Supplier<InventoryTransaction> transaction,
                         Predicate<ItemStack> deposit, EquipmentJournal journal, String label) {
        this(inventory, transaction, deposit, journal, label, null, null);
    }

    public TransferItems(InventoryBridge inventory, Supplier<InventoryTransaction> transaction,
                         Predicate<ItemStack> deposit, EquipmentJournal journal, String label,
                         BiConsumer<TickContext, InventoryTransaction> before, Consumer<TickContext> confirmed) {
        super("transfer-items");
        this.inventory = inventory;
        this.transaction = transaction;
        this.deposit = deposit;
        this.journal = journal;
        this.label = label;
        this.before = before;
        this.confirmed = confirmed;
        limit(1_200);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        ticket = null;
        transfers = 0;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Lease lease = ctx.leases().holder(Resource.INVENTORY)
            .filter(l -> l.owner().equals(ctx.owner())).orElseThrow();
        if (!inventory.container()) return fail(FailureCode.REFUSED, "owned open container required");
        if (ticket != null) {
            if (ticket.failed()) return fail(FailureCode.PREEMPTED, inventory.status());
            if (ticket.expired(ctx.nowMs() - ctx.clock().frozenMs())) {
                return fail(FailureCode.TIMEOUT, "container transfer unconfirmed");
            }
            if (!ticket.confirmed()) return new Running("waiting for source and destination receipts");
            if (confirmed != null) confirmed.accept(ctx);
            transfers++;
            ctx.progress(new ProgressEvidence(EvidenceKind.TRANSACTION_CONFIRMED, 1, label));
            inventory.release(lease);
            ticket = null;
            if (deposit == null) return Success.INSTANCE;
        }
        if (deposit != null && !inventory.hasMatchingItem(deposit)) return Success.INSTANCE;
        if (transfers >= 72) return fail(FailureCode.BUDGET, "bounded deposit unfinished after 72 confirmed clicks");
        if (!inventory.readyForClick(lease)) return new Running("settling transfer click");
        try {
            String owner = ctx.owner();
            int count = transfers + 1;
            InventoryTransaction next = transaction.get();
            if (before != null) before.accept(ctx, next);
            ticket = inventory.click(next, lease, ctx.nowMs() - ctx.clock().frozenMs(), detail -> {
                journal.milestone(ctx, owner, label + " transferred=" + count + " " + detail);
            });
        } catch (OperationFailure ex) {
            return fail(ex.code(), ex.getMessage());
        } catch (IllegalStateException ex) {
            return fail(FailureCode.REFUSED, ex.getMessage());
        }
        return new Running("confirming transfer");
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        if (ticket != null) ticket.delay(ms);
    }
}
