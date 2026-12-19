package com.hunterbuddy.behavior.mc.inventory;

import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.matchingCount;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge.Stage;
import com.hunterbuddy.behavior.mc.inventory.InventoryCursor.StackValue;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.util.QuietClicks;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class InventoryConfirmations {
    private final WorldReader world;
    private final InventoryScreenSession session;
    private final InventoryTickets tickets;
    private final InventoryQuietPeriod quiet;
    private final InventoryEmitter emitter;

    InventoryConfirmations(WorldReader world, InventoryScreenSession session, InventoryTickets tickets, InventoryQuietPeriod quiet, InventoryEmitter emitter) {
        this.world = world;
        this.session = session;
        this.tickets = tickets;
        this.quiet = quiet;
        this.emitter = emitter;
    }

    void acceptSlot(int slot, ItemStack stack) {
        if (tickets.current() == null || tickets.current().stage() != Stage.SENT && tickets.current().stage() != Stage.RETURNING) return;
        tickets.current().receive(slot, stack.copy());
        confirm();
    }

    void acceptCursor(StackValue cursor) {
        if (tickets.current() == null) return;
        tickets.current().cursor(cursor);
        confirm();
    }

    private void confirm() {
        if (tickets.current().confirmed() || tickets.current().stage() != Stage.SENT && tickets.current().stage() != Stage.RETURNING) return;
        InventoryTransaction tx = tickets.current().transaction();
        if (tx.transferCount() > 0) {
            confirmBoundedPickup();
            return;
        }
        ItemStack source = tickets.current().receivedAt(tx.fromSlot());
        if (source == null) return;
        ItemStack before = tickets.current().beforeAt(tx.fromSlot());
        boolean received = false;
        if (tx.action() == ContainerInput.SWAP) {
            ItemStack destination = tickets.current().receivedAt(tx.toSlot());
            received = destination != null && ItemStack.matches(destination, before)
                && ItemStack.matches(source, tickets.current().beforeAt(tx.toSlot()));
        } else if (tx.action() == ContainerInput.QUICK_MOVE) {
            int remaining = source.isEmpty() ? 0 : ItemStack.isSameItemSameComponents(source, before) ? source.getCount() : before.getCount();
            int moved = before.getCount() - remaining;
            int gained = 0;
            boolean fromPlayer = session.handler().slots.get(tx.fromSlot()).container == world.client().player.getInventory();
            for (Slot slot : session.handler().slots) {
                if ((slot.container == world.client().player.getInventory()) == fromPlayer) continue;
                ItemStack next = tickets.current().receivedAt(slot.index);
                if (next == null) continue;
                ItemStack previous = tickets.current().beforeAt(slot.index);
                gained += matchingCount(next, before) - matchingCount(previous, before);
            }
            received = moved > 0 && gained == moved;
        } else {
            received = source.isEmpty() && tickets.current().cursor() != null && tickets.current().cursor().id().equals(tx.expectedItemId())
                && tickets.current().cursor().count() == tx.expectedCount();
        }
        if (received) {
            if (tickets.current().stage() == Stage.SENT) tickets.current().confirmStage();
            tickets.current().confirmByServer();
            tickets.current().announce("TRANSACTION_CONFIRMED syncId=" + tx.syncId() + " from=" + tx.fromSlot() + " to=" + tx.toSlot());
        }
    }

    private void confirmBoundedPickup() {
        InventoryTransaction tx = tickets.current().transaction();
        ItemStack before = tickets.current().beforeAt(tx.fromSlot());
        ItemStack source = tickets.current().receivedAt(tx.fromSlot());
        ItemStack destination = tickets.current().receivedAt(tx.toSlot());
        int destinationBefore = matchingCount(tickets.current().beforeAt(tx.toSlot()), before);
        if (tickets.current().partialReturning()) {
            if (source == null || destination == null || tickets.current().cursor() == null || tickets.current().cursor().count() != 0
                || matchingCount(source, before) != before.getCount() - tickets.current().partialMoved()
                || matchingCount(destination, before) != destinationBefore + tickets.current().partialMoved()) return;
            if (tickets.current().stage() == Stage.SENT) tickets.current().confirmStage();
            tickets.current().confirmByServer();
            tickets.current().announce("BOUNDED_TRANSACTION_CONFIRMED syncId=" + tx.syncId() + " moved=" + tickets.current().partialMoved());
            return;
        }
        int moved = tickets.current().partialStarted() ? tickets.current().partialMoved() + 1 : 0;
        if (tickets.current().cursor() == null || !tickets.current().cursor().id().equals(tx.expectedItemId())
            || tickets.current().cursor().count() != before.getCount() - moved) return;
        if (!tickets.current().partialStarted() && (source == null || !source.isEmpty())) return;
        if (tickets.current().partialStarted() && (destination == null
            || matchingCount(destination, before) != destinationBefore + moved)) return;
        tickets.current().partialProgress(moved);
    }

    void advanceBoundedPickup() {
        if (tickets.current() == null || tickets.current().transaction().transferCount() == 0 || !tickets.current().partialReady()
            || tickets.current().confirmed() || !session.isOurs()
            || tickets.current().stage() != Stage.SENT && tickets.current().stage() != Stage.RETURNING) return;
        if (tickets.current().stage() == Stage.RETURNING ? !QuietClicks.readyOrSettle() : !quiet.readyForClick(tickets.current().lease())) return;
        InventoryTransaction tx = tickets.current().transaction();
        boolean returning = tickets.current().stage() == Stage.RETURNING || tickets.current().partialMoved() >= tx.transferCount();
        tickets.current().startPartialStep(returning);
        ItemStack destination = tickets.current().receivedAt(tx.toSlot());
        tickets.current().clearReceived();
        if (returning) tickets.current().receive(tx.toSlot(), destination == null ? tickets.current().beforeAt(tx.toSlot()) : destination);
        tickets.current().cursor(null);
        emitter.emit(returning ? tx.fromSlot() : tx.toSlot(), returning ? 0 : 1, ContainerInput.PICKUP);
    }
}
