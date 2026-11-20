package com.hunterbuddy.behavior.mc.inventory;

import java.util.function.LongSupplier;

final class InventorySuspension {
    private final LongSupplier ticks;
    private final InventoryScreenSession session;
    private long suspendedAt = -1;

    InventorySuspension(LongSupplier ticks, InventoryScreenSession session) {
        this.ticks = ticks;
        this.session = session;
    }

    long since() {
        return suspendedAt;
    }

    void mark() {
        if (suspendedAt < 0) suspendedAt = ticks.getAsLong();
    }

    void resume() {
        session.resumeRequest(suspendedAt);
        suspendedAt = -1;
    }

    void clear() {
        suspendedAt = -1;
    }
}
