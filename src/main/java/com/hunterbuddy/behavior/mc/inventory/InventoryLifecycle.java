package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Lease;
import net.minecraft.screen.slot.SlotActionType;

final class InventoryLifecycle {
    private final WorldReader world;
    private final InventoryScreenSession session;
    private final PlayerReceipts receipts;
    private final InventoryTickets tickets;
    private final InventoryManual manual;
    private final InventoryQuarantine quarantine;
    private final InventoryQuietPeriod quiet;
    private final InventorySuspension suspension;
    private final InventoryConfirmations confirmations;
    private final InventoryCursor cursor;
    private final InventoryScreens screens;

    InventoryLifecycle(WorldReader world, InventoryScreenSession session, PlayerReceipts receipts, InventoryTickets tickets, InventoryManual manual,
                       InventoryQuarantine quarantine, InventoryQuietPeriod quiet, InventorySuspension suspension, InventoryConfirmations confirmations,
                       InventoryCursor cursor, InventoryScreens screens) {
        this.world = world;
        this.session = session;
        this.receipts = receipts;
        this.tickets = tickets;
        this.manual = manual;
        this.quarantine = quarantine;
        this.quiet = quiet;
        this.suspension = suspension;
        this.confirmations = confirmations;
        this.cursor = cursor;
        this.screens = screens;
    }

    void suspend() {
        suspension.mark();
        boolean pickupInterrupted = (tickets.current() != null && !tickets.current().finished() && tickets.current().transaction().action() == SlotActionType.PICKUP);
        if (pickupInterrupted) cursor.release(tickets.current().lease());
    }

    void resume() {
        suspension.resume();
    }

    void stop() {
        if (manual.hasLease()) return;
        suspension.clear();
        session.cancelRequest();
        if (tickets.current() != null && !tickets.current().finished()) cursor.release(tickets.current().lease());
        else if (session.isOurs() && !session.handler().getCursorStack().isEmpty()) quarantine.quarantine("cursor belongs to another actor at stop");
        else if (session.isOurs()) screens.close();
    }

    void stopManual(Lease lease) {
        manual.drop(lease);
        stop();
    }

    void advance() {
        manual.advance();
        session.expireRequest(suspension.since());
        cursor.drain();
        confirmations.advanceBoundedPickup();
        cursor.advanceReturn();
        quarantine.advance();
    }

    void worldLost() {
        manual.worldLost();
        quiet.reset();
        receipts.clear();
        if (tickets.current() != null && !tickets.current().finished()) quarantine.quarantine("session ended during an inventory transaction");
        quarantine.forgetDisowned();
        session.forgetScreen();
        cursor.clear();
    }
}
