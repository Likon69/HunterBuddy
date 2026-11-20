package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge.ManualTicket;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.LeaseState;
import com.hunterbuddy.behavior.resource.Resource;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

final class InventoryManual {
    private final WorldReader world;
    private final InventoryScreenSession session;
    private final InventoryPlanner planner;
    private final InventoryQuarantine quarantine;
    private final InventoryTickets tickets;
    private final InventoryQuietPeriod quiet;
    private final InventoryEpoch epoch;
    private final InventoryEmitter emitter;
    private ManualTicket manual;
    private Lease manualLease;

    InventoryManual(WorldReader world, InventoryScreenSession session, InventoryPlanner planner, InventoryQuarantine quarantine, InventoryTickets tickets,
                    InventoryQuietPeriod quiet, InventoryEpoch epoch, InventoryEmitter emitter) {
        this.world = world;
        this.session = session;
        this.planner = planner;
        this.quarantine = quarantine;
        this.tickets = tickets;
        this.quiet = quiet;
        this.epoch = epoch;
        this.emitter = emitter;
    }

    ManualTicket current() {
        return manual;
    }

    boolean hasLease() {
        return manualLease != null;
    }

    void lease(Lease lease) { if (lease.owner().equals("mcp:inventory")) manualLease = lease; }

    boolean ready() { return !world.legacyRegear() && quarantine.cause() == null && (tickets.current() == null || tickets.current().finished()); }

    boolean transactionPending() {
        return tickets.current() != null && !tickets.current().finished() || manual != null && !manual.confirmed() && !manual.failed();
    }

    boolean authority(int syncId, int revision) { return manual != null && !manual.failed() && session.isOurs() && manual.syncId() == syncId && revision > manual.revision(); }

    ManualTicket click(int slot, int button, SlotActionType action, Lease lease, long nowMs) {
        InventoryLeases.require(lease, Resource.INVENTORY); InventoryLeases.require(lease, Resource.SCREEN);
        lease(lease);
        if (!quiet.readyForClick(lease) || !session.ready() || quarantine.cause() != null) throw new IllegalArgumentException("inventory not ready");
        if (transactionPending()) throw new IllegalArgumentException("inventory transaction already pending");
        boolean invalidSlotAction = (slot < 0 || slot >= session.handler().slots.size() || action != SlotActionType.PICKUP
            && action != SlotActionType.QUICK_MOVE && action != SlotActionType.SWAP);
        if (invalidSlotAction) throw new IllegalArgumentException("invalid slot action");
        if (action == SlotActionType.SWAP ? button < 0 || button > 8 : button < 0 || button > 1) throw new IllegalArgumentException("invalid slot button");
        Slot source = session.handler().slots.get(slot);
        ItemStack cursor = session.handler().getCursorStack();
        if (action != SlotActionType.SWAP && source.getStack().isEmpty() && cursor.isEmpty()) throw new IllegalArgumentException("empty slot and cursor");
        if (!source.getStack().isEmpty() && !source.canTakeItems(world.client().player)) throw new IllegalArgumentException("slot cannot be taken");
        if (action == SlotActionType.PICKUP && !cursor.isEmpty() && !source.canInsert(cursor)) throw new IllegalArgumentException("slot cannot accept cursor");
        if (action == SlotActionType.SWAP) {
            Slot destination = session.playerSlot(button);
            if (destination.id == source.id) throw new IllegalArgumentException("same swap slot");
            boolean swapRefused = (!destination.canInsert(source.getStack()) || !destination.getStack().isEmpty() && !source.canInsert(destination.getStack()));
            if (swapRefused) throw new IllegalArgumentException("swap destination refused");
            boolean swapExceedsCapacity = (source.getStack().getCount() > destination.getMaxItemCount(source.getStack()) || !destination.getStack().isEmpty()
                && destination.getStack().getCount() > source.getMaxItemCount(destination.getStack()));
            if (swapExceedsCapacity) throw new IllegalArgumentException("swap exceeds slot capacity");
        }
        if (action == SlotActionType.QUICK_MOVE && !planner.depositAllowed(source)) throw new IllegalArgumentException("deposit would enter the reserve of 25 obsidian");
        manual = new ManualTicket(session.handler(), slot, button, action, nowMs);
        epoch.advance();
        emitter.emit(slot, button, action);
        return manual;
    }

    void read() { if (manual != null && manual.expired(System.currentTimeMillis())) { manual = null; epoch.advance(); } }

    boolean claimScreen(Lease lease) {
        InventoryLeases.require(lease, Resource.INVENTORY); InventoryLeases.require(lease, Resource.SCREEN);
        lease(lease);
        if (!world.available() || quarantine.cause() != null || transactionPending() || !(world.client().currentScreen instanceof HandledScreen<?>)) return false;
        session.claimManualScreen();
        return true;
    }

    void drop(Lease lease) {
        if (manualLease == lease) { manualLease = null; manual = null; }
    }

    void advance() {
        if (manualLease != null && manualLease.state() == LeaseState.RELEASED && !transactionPending()
            && (!world.available() || world.client().player.currentScreenHandler.getCursorStack().isEmpty())) { manualLease = null; manual = null; }
    }

    void foreignClick(int syncId) {
        manualLease = null;
        if (manual != null && syncId == manual.syncId() && !manual.confirmed()) manual.fail();
        manual = null;
    }

    void worldLost() {
        manualLease = null;
        if (manual != null) manual.fail();
        manual = null;
    }
}
