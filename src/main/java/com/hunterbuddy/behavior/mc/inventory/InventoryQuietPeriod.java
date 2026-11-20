package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.function.LongSupplier;

final class InventoryQuietPeriod {
    private final WorldReader world;
    private final LongSupplier ticks;
    private Lease quietLease;
    private long quietAt = -1;

    InventoryQuietPeriod(WorldReader world, LongSupplier ticks) {
        this.world = world;
        this.ticks = ticks;
    }

    boolean readyForClick(Lease lease) {
        InventoryLeases.require(lease, Resource.INVENTORY);
        if (!world.available()) return false;
        if (quietLease == lease && quietAt == ticks.getAsLong()) return true;
        if (!com.hunterbuddy.util.QuietClicks.readyOrSettle()) return false;
        quietLease = lease;
        quietAt = ticks.getAsLong();
        return true;
    }

    void reset() {
        quietLease = null;
        quietAt = -1;
    }
}
