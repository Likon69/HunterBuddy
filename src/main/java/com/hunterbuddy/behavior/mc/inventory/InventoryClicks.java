package com.hunterbuddy.behavior.mc.inventory;

import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.capacity;
import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.matches;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge.Ticket;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

final class InventoryClicks {
    private final WorldReader world;
    private final InventoryScreenSession session;
    private final InventoryPlanner planner;
    private final InventoryQuietPeriod quiet;
    private final InventoryQuarantine quarantine;
    private final InventoryTickets tickets;
    private final InventoryEpoch epoch;
    private final InventoryEmitter emitter;

    InventoryClicks(WorldReader world, InventoryScreenSession session, InventoryPlanner planner, InventoryQuietPeriod quiet, InventoryQuarantine quarantine,
                    InventoryTickets tickets, InventoryEpoch epoch, InventoryEmitter emitter) {
        this.world = world;
        this.session = session;
        this.planner = planner;
        this.quiet = quiet;
        this.quarantine = quarantine;
        this.tickets = tickets;
        this.epoch = epoch;
        this.emitter = emitter;
    }

    Ticket click(InventoryTransaction transaction, Lease lease, long nowMs, Consumer<String> confirmed) {
        InventoryLeases.require(lease, Resource.INVENTORY);
        InventoryLeases.require(lease, Resource.SCREEN);
        if (!quiet.readyForClick(lease)) throw new IllegalStateException("inventory clicks need settling");
        boolean clickAuthorityUnavailable = !session.ready() || quarantine.cause() != null || !session.handler().getCarried().isEmpty();
        if (clickAuthorityUnavailable) throw new IllegalStateException("inventory authority or empty cursor required");
        if (tickets.current() != null && !tickets.current().finished()) throw new IllegalStateException("inventory transaction already pending");
        boolean transactionOutOfRange = (session.handler().containerId != transaction.syncId() || transaction.fromSlot() >= session.handler().slots.size()
            || transaction.toSlot() >= session.handler().slots.size());
        if (transactionOutOfRange) {
            throw new IllegalStateException("inventory handler changed");
        }
        Slot from = session.handler().slots.get(transaction.fromSlot());
        Slot to = session.handler().slots.get(transaction.toSlot());
        if (!matches(from.getItem(), transaction.expectedItemId(), transaction.expectedCount()) || !from.mayPickup(world.client().player)) {
            throw new IllegalStateException("source item changed");
        }
        if (transaction.action() == ContainerInput.SWAP && (to.container != world.client().player.getInventory()
            || to.getContainerSlot() < 0 || to.getContainerSlot() > 8 || !to.mayPlace(from.getItem()) || !from.mayPlace(to.getItem())
            || from.getItem().getCount() > to.getMaxStackSize(from.getItem()) || to.getItem().getCount() > from.getMaxStackSize(to.getItem()))) {
            throw new IllegalStateException("SWAP requires a hotbar destination");
        }
        if (transaction.transferCount() > 0 && (!session.container()
            || from.container == world.client().player.getInventory() || to.container != world.client().player.getInventory()
            || !to.mayPlace(from.getItem()) || capacity(to, from.getItem()) < transaction.transferCount())) {
            throw new IllegalStateException("bounded pickup requires a container source and enough player stack capacity");
        }
        if (transaction.action() == ContainerInput.QUICK_MOVE && !session.container()) {
            throw new IllegalStateException("QUICK_MOVE requires a container");
        }
        if (transaction.action() == ContainerInput.QUICK_MOVE && !planner.depositAllowed(from)) throw new IllegalStateException("deposit would enter the reserve of 25 obsidian");
        epoch.advance();
        tickets.begin(new Ticket(transaction, lease, nowMs, session.handler().getStateId(), Objects.requireNonNull(confirmed)));
        tickets.current().snapshot(session.handler().slots.stream().map(slot -> slot.getItem().copy()).toList());
        emitter.emit(transaction.fromSlot(), transaction.action() == ContainerInput.SWAP ? to.getContainerSlot() : 0, transaction.action());
        return tickets.current();
    }
}
