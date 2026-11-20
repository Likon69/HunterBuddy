package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge.Ticket;

final class InventoryTickets {
    private final InventoryScreenSession session;
    private Ticket ticket;

    InventoryTickets(InventoryScreenSession session) {
        this.session = session;
    }

    Ticket current() {
        return ticket;
    }

    void begin(Ticket next) {
        ticket = next;
    }

    void clear() {
        ticket = null;
    }

    boolean receiptAuthority() {
        return ticket != null && session.isOurs();
    }
}
