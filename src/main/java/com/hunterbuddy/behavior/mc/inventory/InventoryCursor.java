package com.hunterbuddy.behavior.mc.inventory;

import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.item;
import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.matches;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge.Stage;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.GatePolicy;
import com.hunterbuddy.behavior.resource.Lease;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SetCursorItemS2CPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

final class InventoryCursor {
    record StackValue(String id, int count) {
        static StackValue of(ItemStack stack) { return new StackValue(item(stack), stack.getCount()); }
    }

    private record CursorReceipt(WorldIdentity identity, long epoch, Object connection, StackValue stack, ItemStack detailed) {
    }

    private final WorldReader world;
    private final LongSupplier ticks;
    private final InventoryScreenSession session;
    private final InventoryTickets tickets;
    private final InventoryManual manual;
    private final InventoryQuarantine quarantine;
    private final InventoryConfirmations confirmations;
    private final InventoryEpoch epoch;
    private final InventoryEmitter emitter;
    private final Deque<CursorReceipt> cursors = new ArrayDeque<>();

    InventoryCursor(WorldReader world, LongSupplier ticks, InventoryScreenSession session, InventoryTickets tickets, InventoryManual manual,
                    InventoryQuarantine quarantine, InventoryConfirmations confirmations, InventoryEpoch epoch, InventoryEmitter emitter) {
        this.world = world;
        this.ticks = ticks;
        this.session = session;
        this.tickets = tickets;
        this.manual = manual;
        this.quarantine = quarantine;
        this.confirmations = confirmations;
        this.epoch = epoch;
        this.emitter = emitter;
    }

    boolean release(Lease lease) {
        boolean leaseAlreadyReleased = (tickets.current() == null || tickets.current().lease() != lease || tickets.current().stage() == Stage.QUARANTINED
            || tickets.current().stage() == Stage.RELEASED);
        if (leaseAlreadyReleased) return true;
        if (tickets.current().stage() != Stage.RETURNING) {
            tickets.current().beginReturn(ticks.getAsLong());
        }
        return restoreCursor();
    }

    private boolean restoreCursor() {
        if (tickets.current().transaction().transferCount() > 0) {
            if (tickets.current().confirmed()) { tickets.current().released(); return true; }
            if (!session.isOurs()) { quarantine.quarantine("bounded pickup lost its inventory authority"); return true; }
            return false;
        }
        if (tickets.current().transaction().action() != SlotActionType.PICKUP && tickets.current().confirmed()) { tickets.current().released(); return true; }
        if (!session.isOurs()) {
            quarantine.quarantine("inventory handler or player authority changed");
            return true;
        }
        if (tickets.current().transaction().action() != SlotActionType.PICKUP && session.handler().getCursorStack().isEmpty()) {
            if (!tickets.current().confirmed()) return false;
            tickets.current().released();
            return true;
        }
        if (tickets.current().cursor() == null && !tickets.current().emittedReturn()) return false;
        if (tickets.current().cursor() != null && tickets.current().cursor().count() == 0) {
            tickets.current().released();
            return true;
        }
        if (!tickets.current().emittedReturn() && tickets.current().cursor() != null) {
            Slot from = session.handler().slots.get(tickets.current().transaction().fromSlot());
            if (session.handler().getCursorStack().isEmpty()) return false;
            if (!matches(session.handler().getCursorStack(), tickets.current().transaction().expectedItemId(), tickets.current().transaction().expectedCount())
                || !ItemStack.areEqual(session.handler().getCursorStack(), tickets.current().beforeAt(tickets.current().transaction().fromSlot()))
                || !from.getStack().isEmpty() || !from.canInsert(session.handler().getCursorStack())) {
                quarantine.quarantine("cursor cannot be returned safely");
                return true;
            }
            if (!com.hunterbuddy.util.QuietClicks.readyOrSettle()) return false;
            tickets.current().markReturnEmitted();
            tickets.current().cursor(null);
            emitter.emit(from.id, 0, SlotActionType.PICKUP);
        }
        return false;
    }

    void drain() {
        synchronized (cursors) {
            while (!cursors.isEmpty()) {
                CursorReceipt receipt = cursors.removeFirst();
                boolean manualReceiptMatches = (manual.current() != null && receipt.epoch() == epoch.current() && receipt.identity().equals(session.identity())
                    && session.isOurs() && world.client().getNetworkHandler() != null
                    && receipt.connection() == world.client().getNetworkHandler().getConnection());
                if (manualReceiptMatches) { manual.current().cursor(receipt.detailed().copy()); manual.current().confirm(session.handler()); }
                boolean transferReceiptMatches = (tickets.current() != null && receipt.epoch() == epoch.current()
                    && receipt.identity().equals(session.identity()) && world.available() && world.client().getNetworkHandler() != null
                    && receipt.connection() == world.client().getNetworkHandler().getConnection());
                if (transferReceiptMatches) confirmations.acceptCursor(receipt.stack());
            }
        }
    }

    void advanceReturn() {
        if (tickets.current() != null && tickets.current().stage() == Stage.RETURNING) {
            if (!restoreCursor() && ticks.getAsLong() - tickets.current().revokeAt() >= GatePolicy.LEGACY.inventoryGraceTicks()) quarantine.quarantine(
                "cursor return not confirmed within 20 ticks");
        }
    }

    void receive(WorldIdentity captured, Object connection, SetCursorItemS2CPacket packet) {
        synchronized (cursors) {
            if (cursors.size() >= 64) cursors.removeFirst();
            cursors.addLast(new CursorReceipt(captured, epoch.current(), connection, StackValue.of(packet.contents()), packet.contents().copy()));
        }
    }

    void clear() {
        synchronized (cursors) { cursors.clear(); }
    }
}
