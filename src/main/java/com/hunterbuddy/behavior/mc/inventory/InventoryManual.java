package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge.ManualTicket;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.LeaseState;
import com.hunterbuddy.behavior.resource.Resource;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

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

    ManualTicket click(int slot, int button, ContainerInput action, Lease lease, long nowMs) {
        InventoryLeases.require(lease, Resource.INVENTORY); InventoryLeases.require(lease, Resource.SCREEN);
        lease(lease);
        if (!quiet.readyForClick(lease) || !session.ready() || quarantine.cause() != null) throw new IllegalArgumentException("inventory not ready");
        if (transactionPending()) throw new IllegalArgumentException("inventory transaction already pending");
        boolean invalidSlotAction = (slot < 0 || slot >= session.handler().slots.size() || action != ContainerInput.PICKUP
            && action != ContainerInput.QUICK_MOVE && action != ContainerInput.SWAP);
        if (invalidSlotAction) throw new IllegalArgumentException("invalid slot action");
        if (action == ContainerInput.SWAP ? button < 0 || button > 8 : button < 0 || button > 1) throw new IllegalArgumentException("invalid slot button");
        Slot source = session.handler().slots.get(slot);
        ItemStack cursor = session.handler().getCarried();
        if (action != ContainerInput.SWAP && source.getItem().isEmpty() && cursor.isEmpty()) throw new IllegalArgumentException("empty slot and cursor");
        if (!source.getItem().isEmpty() && !source.mayPickup(world.client().player)) throw new IllegalArgumentException("slot cannot be taken");
        if (action == ContainerInput.PICKUP && !cursor.isEmpty() && !source.mayPlace(cursor)) throw new IllegalArgumentException("slot cannot accept cursor");
        if (action == ContainerInput.SWAP) {
            Slot destination = session.playerSlot(button);
            if (destination.index == source.index) throw new IllegalArgumentException("same swap slot");
            boolean swapRefused = !destination.mayPlace(source.getItem()) || !destination.getItem().isEmpty() && !source.mayPlace(destination.getItem());
            if (swapRefused) throw new IllegalArgumentException("swap destination refused");
            boolean swapExceedsCapacity = (source.getItem().getCount() > destination.getMaxStackSize(source.getItem()) || !destination.getItem().isEmpty()
                && destination.getItem().getCount() > source.getMaxStackSize(destination.getItem()));
            if (swapExceedsCapacity) throw new IllegalArgumentException("swap exceeds slot capacity");
        }
        if (action == ContainerInput.QUICK_MOVE && !planner.depositAllowed(source)) throw new IllegalArgumentException("deposit would enter the reserve of 25 obsidian");
        manual = new ManualTicket(session.handler(), slot, button, action, nowMs);
        epoch.advance();
        emitter.emit(slot, button, action);
        return manual;
    }

    void read() { if (manual != null && manual.expired(System.currentTimeMillis())) { manual = null; epoch.advance(); } }

    boolean claimScreen(Lease lease) {
        InventoryLeases.require(lease, Resource.INVENTORY); InventoryLeases.require(lease, Resource.SCREEN);
        lease(lease);
        if (!world.available() || quarantine.cause() != null || transactionPending() || !(world.client().gui.screen() instanceof AbstractContainerScreen<?>)) return false;
        session.claimManualScreen();
        return true;
    }

    void drop(Lease lease) {
        if (manualLease == lease) { manualLease = null; manual = null; }
    }

    void advance() {
        if (manualLease != null && manualLease.state() == LeaseState.RELEASED && !transactionPending()
            && (!world.available() || world.client().player.containerMenu.getCarried().isEmpty())) { manualLease = null; manual = null; }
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
