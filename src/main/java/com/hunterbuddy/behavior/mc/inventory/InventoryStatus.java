package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge.Stage;

final class InventoryStatus {
    private final InventoryQuarantine quarantine;
    private final InventoryManual manual;
    private final InventoryTickets tickets;

    InventoryStatus(InventoryQuarantine quarantine, InventoryManual manual, InventoryTickets tickets) {
        this.quarantine = quarantine;
        this.manual = manual;
        this.tickets = tickets;
    }

    String alertStatus() {
        return quarantine.cause() != null || tickets.current() != null && tickets.current().stage() == Stage.RETURNING ? status() : null;
    }

    String status() {
        if (quarantine.cause() != null) return "INVENTORY QUARANTINED: " + quarantine.cause();
        if (manual.current() != null) return "INVENTORY MANUAL " + (manualStatus()) + " syncId=" + manual.current().syncId();
        return tickets.current() == null ? "INVENTORY idle" : "INVENTORY " + tickets.current().stage() + " syncId=" + tickets.current().transaction().syncId();
    }

    private String manualStatus() {
        if (manual.current().confirmed()) {
            return "CONFIRMED";
        }
        if (manual.current().failed() || manual.current().expired(System.currentTimeMillis())) {
            return "UNCONFIRMED";
        }
        return "PENDING";
    }

}
