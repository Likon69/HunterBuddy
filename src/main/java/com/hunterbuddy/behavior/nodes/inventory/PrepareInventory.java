package com.hunterbuddy.behavior.nodes.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import com.hunterbuddy.behavior.mc.inventory.HotbarSwapLine;

public final class PrepareInventory extends Action {
    private static final int INVENTORY_WAIT_TICKS = 300;
    private long unavailableSince;
    private final InventoryLayout layout;
    private final InventoryBridge inventory;
    private final EquipmentJournal journal;
    private final Predicate<ItemStack> held;
    private final int target;
    private InventoryBridge.Ticket ticket;
    private int attempts;

    public PrepareInventory(InventoryLayout layout, InventoryBridge inventory, EquipmentJournal journal, Predicate<ItemStack> held, int target) {
        super("prepare-inventory");
        this.layout = layout;
        this.inventory = inventory;
        this.journal = journal;
        this.held = Objects.requireNonNull(held);
        this.target = target;
        limit(400);
    }

    @Override
    protected void onActionStart(TickContext ctx) { ticket = null; attempts = 0; unavailableSince = -1; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (!inventory.playerClaimable()) return waitForInventory(ctx);
        unavailableSince = -1;
        Lease lease = ctx.leases().holder(Resource.INVENTORY).filter(l -> l.owner().equals(ctx.owner())).orElseThrow();
        if (ticket != null) {
            if (ticket.failed()) return fail(FailureCode.PREEMPTED, inventory.status());
            if (ticket.expired(ctx.nowMs() - ctx.clock().frozenMs())) return fail(FailureCode.TIMEOUT, "player click unconfirmed");
            if (!ticket.confirmed()) return new Running("waiting for player inventory confirmation");
            inventory.release(lease);
            ticket = null;
        }
        if (!inventory.claimPlayer(lease)) return fail(FailureCode.PREEMPTED, "player inventory unavailable or foreign screen");
        if (held.test(layout.stack(target))) return Success.INSTANCE;
        int from = layout.find(held, 0);
        int to = target;
        if (from < 0) return fail(FailureCode.MISSING_ITEM, "required item missing");
        if (!inventory.readyForClick(lease)) return new Running("settling player inventory");
        if (++attempts > 18) return fail(FailureCode.BUDGET, "layout click budget exhausted");
        String owner = ctx.owner();
        HotbarSwapLine.write(from, to, layout.stack(from), layout.stack(to), owner);
        ticket = inventory.click(inventory.playerSwap(from, to), lease, ctx.nowMs() - ctx.clock().frozenMs(),
            detail -> journal.milestone(ctx, owner, "transferred player layout " + detail));
        return new Running("organizing hotbar");
    }

    private NodeResult waitForInventory(TickContext ctx) {
        if (unavailableSince < 0) unavailableSince = ctx.tick();
        return ctx.tick() - unavailableSince >= INVENTORY_WAIT_TICKS
            ? fail(FailureCode.PREEMPTED, "player inventory unavailable or foreign screen")
            : new Running("waiting for the player inventory");
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) { if (ticket != null) ticket.delay(ms); }
}
